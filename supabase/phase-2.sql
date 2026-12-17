-- Run in the EXISTING expenses project. No writes to existing expense/account rows.
begin;
create table if not exists public.masrofy_records (
  owner uuid not null default auth.uid() references auth.users(id),
  id uuid not null default gen_random_uuid(),
  kind text not null check (kind in ('income','transfer','bill','installment','circle','goal','order','payment','category','month_budget')),
  payload jsonb not null check (jsonb_typeof(payload) = 'object' and octet_length(payload::text) <= 16000),
  created_at timestamptz not null default now(),
  primary key (owner,id)
);
alter table public.masrofy_records enable row level security;
alter table public.masrofy_records force row level security;
revoke all on public.masrofy_records from anon;
grant select, insert, update, delete on public.masrofy_records to authenticated;
drop policy if exists masrofy_select_own on public.masrofy_records;
drop policy if exists masrofy_insert_own on public.masrofy_records;
drop policy if exists masrofy_update_own on public.masrofy_records;
drop policy if exists masrofy_delete_own on public.masrofy_records;
create policy masrofy_select_own on public.masrofy_records for select to authenticated using ((select auth.uid()) = owner);
create policy masrofy_insert_own on public.masrofy_records for insert to authenticated with check ((select auth.uid()) = owner);
create policy masrofy_update_own on public.masrofy_records for update to authenticated using ((select auth.uid()) = owner) with check ((select auth.uid()) = owner);
create policy masrofy_delete_own on public.masrofy_records for delete to authenticated using ((select auth.uid()) = owner);
-- Null for old entries. Optional; no backfill.
alter table public.expenses add column if not exists item_qty numeric check (item_qty > 0), add column if not exists item_unit text check (length(item_unit) <= 32);
-- Prevent duplicate monthly bills and one-off payouts, including two devices writing together.
create unique index if not exists masrofy_unique_month_budget
 on public.masrofy_records (owner,(payload->>'month')) where kind='month_budget';
create unique index if not exists masrofy_unique_bill_month
 on public.masrofy_records (owner,(payload->>'target'),left(payload->>'date',7))
 where kind='payment' and payload->>'mode'='pay' and payload->>'plan'='bill';
create unique index if not exists masrofy_unique_circle_payout
 on public.masrofy_records (owner,(payload->>'target')) where kind='payment' and payload->>'mode'='payout';
alter table public.expenses add column if not exists backup_origin_id bigint;
create unique index if not exists expenses_unique_backup_origin
 on public.expenses(user_id,backup_origin_id);

-- Import a same-account backup, append-only. Never overwrite an account, expense
-- or commitment. Account IDs in restored movements are mapped by wallet name.
create or replace function public.masrofy_restore_backup(backup jsonb) returns jsonb
language plpgsql security invoker set search_path='' as $fn$
declare
  me uuid := auth.uid();
  row_json jsonb;
  mapping jsonb := '{}'::jsonb;
  names jsonb := '{}'::jsonb;
  local_id bigint;
  local_name text;
  restored_accounts int := 0;
  restored_expenses int := 0;
  restored_records int := 0;
  ref text;
  content jsonb;
  n int;
begin
  if me is null or backup->>'owner' is distinct from me::text or backup->>'format' is distinct from 'masrofy-backup-v2' then
    raise exception 'Backup account mismatch';
  end if;
  if jsonb_typeof(backup->'accounts') is distinct from 'array' or jsonb_typeof(backup->'expenses') is distinct from 'array' or jsonb_typeof(backup->'records') is distinct from 'array'
     or octet_length(backup::text)>3000000 then raise exception 'Invalid backup'; end if;
  perform pg_advisory_xact_lock(hashtextextended(me::text,73257));
  for row_json in select value from jsonb_array_elements(backup->'accounts') loop
    ref := row_json->>'id';
    if ref is null or ref !~ '^[0-9]+$' or length(coalesce(row_json->>'name','')) not between 1 and 150 then raise exception 'Invalid account'; end if;
    select a.id,a.name into local_id,local_name from public.accounts a where a.user_id=me and a.id=ref::bigint;
    if local_id is null then
      insert into public.accounts(user_id,name,opening_balance)
        values(me,row_json->>'name',coalesce((row_json->>'ob')::numeric,0)) on conflict(user_id,name) do nothing;
      get diagnostics n=row_count; restored_accounts:=restored_accounts+n;
      select a.id,a.name into local_id,local_name from public.accounts a where a.user_id=me and a.name=row_json->>'name';
    end if;
    mapping:=jsonb_set(mapping,array[ref],to_jsonb(local_id),true);
    names:=jsonb_set(names,array[row_json->>'name'],to_jsonb(local_name),true);
  end loop;
  for row_json in select value from jsonb_array_elements(backup->'expenses') loop
    ref := coalesce(row_json->>'backup_origin_id',row_json->>'id');
    if ref is null or ref !~ '^[0-9]+$' then raise exception 'Invalid expense'; end if;
    if not exists (select 1 from public.expenses e where e.user_id=me and ((e.id=ref::bigint and e.backup_origin_id is null) or e.backup_origin_id=ref::bigint)) then
      insert into public.expenses(user_id,spent_on,amount,account,category,note,paid,item_qty,item_unit,backup_origin_id)
        values(me,(row_json->>'spent_on')::date,(row_json->>'amount')::numeric,coalesce(names->>(row_json->>'account'),row_json->>'account'),row_json->>'category',row_json->>'note',
          (row_json->>'paid')::boolean,(row_json->>'item_qty')::numeric,row_json->>'item_unit',ref::bigint)
        on conflict(user_id,backup_origin_id) do nothing;
      get diagnostics n=row_count; restored_expenses:=restored_expenses+n;
    end if;
  end loop;
  for row_json in select value from jsonb_array_elements(backup->'records') loop
    content:=row_json->'payload';
    foreach ref in array array['from','to'] loop
      if content ? ref then
        if not (mapping ? (content->>ref)) then raise exception 'Unmapped payment wallet'; end if;
        content:=jsonb_set(content,array[ref],to_jsonb(mapping->>(content->>ref)),false);
      end if;
    end loop;
    insert into public.masrofy_records(owner,id,kind,payload)
      values(me,(row_json->>'id')::uuid,row_json->>'kind',content) on conflict do nothing;
    get diagnostics n=row_count; restored_records:=restored_records+n;
  end loop;
  return jsonb_build_object('accounts',restored_accounts,'expenses',restored_expenses,'records',restored_records);
end;
$fn$;
revoke all on function public.masrofy_restore_backup(jsonb) from public, anon;
grant execute on function public.masrofy_restore_backup(jsonb) to authenticated;
commit;
