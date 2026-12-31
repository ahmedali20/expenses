-- Run once in the EXISTING "expenses" project: Supabase dashboard -> SQL Editor -> Run.
-- Additive only: no existing row is changed or deleted, and it is safe to run twice.
begin;

-- 1) A flag on each account marking it as a credit card. The app uses it to show
--    the card's debt and the "paid the card" button. Every existing account stays
--    a normal account until you tick the box in the app.
alter table public.accounts add column if not exists is_card boolean not null default false;

-- 2) A stable key for entries the app writes by itself (the monthly installment
--    charge on a card). It stops the same month being posted twice, even if two
--    devices post it at the same moment. Normal expenses leave it empty.
alter table public.expenses add column if not exists auto_key text;
create unique index if not exists expenses_unique_auto_key on public.expenses(user_id, auto_key);

commit;
