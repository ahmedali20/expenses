# مصاريفي

An Arabic, RTL expense tracker. It uses the existing Supabase project and works in the existing Android WebView wrapper. Live user data is never bundled with the app. The separate signed-out demo uses temporary sample data and does not write to Supabase.

## Publishing phase 2

1. Keep a Git revision of the current Pages build. Back up the existing database before changing schema.
2. Run `supabase/phase-2.sql` in the **existing** expenses project's SQL editor. It is additive and transactional. It adds owner-scoped records and optional columns, without replacing the existing tables or changing existing rows. Test in a staging database built from the current schema if there is any doubt about prior schema changes.
3. Publish the contents of this branch to the existing GitHub Pages path. Keep the relative assets and manifest in the same locations. No separate build step is required.
4. Check the sign-in screen and the demo on Pages; then open the user's existing account in the Android app with the user. Verify existing expenses and accounts are visible before entering any new transaction. Check microphone and PWA behavior on the actual device before promising either to the user.

The phase 2 sections that need new tables do not allow writes if the schema has not been set up. The original accounts and expenses still work. A logged-in backup restores missing entries to the same account; it never overwrites existing entries and never restores the device PIN. The PIN is a local screen lock, not encryption or a substitute for OS or account security.

Receipt image recognition runs on device, using models served from the same origin; verify the extracted items before saving. Dashboard and reports count recorded paid and unpaid purchases and bill/installment payments. Transfers, savings contributions and savings-circle payments are not counted as expenses. The app uses an internet connection for sign-in and account data. No household sharing is included.

## Bills, cards and installments (Dec 31, 2026)

Run `supabase/cards-and-bills.sql` once in the same project before using the new parts. It only adds two columns (`accounts.is_card`, `expenses.auto_key`) and a unique index; no row is changed.

- **Bills.** A bill is a recurring item: a name, a due day and the account it is paid from. Its amount is not stored once — it is written every month when the payment is recorded, because bills change. The payment sheet opens with the previous month's amount as a suggestion and shows the difference as you edit it; the bill row shows the actual amount paid, the change against the previous month, the last three payments, and flags a bill that is late or a month with no payment recorded. The "فاضل" figure for unpaid bills is an estimate based on the last known amount.
- **Cards.** Tick "ده كارت ائتمان" in the account sheet. A card's debt is its negative balance, and the "كروت" tab shows the debt, this month's installment charges and a "دفعت الكارت" button.
- **A card charge is debt, not spending.** The monthly installment charge the app posts on a card raises the card's debt only. It is kept out of «صرفت كام الشهر ده», the ledger, the budget and the reports, because no money left his account. Money leaves an account only when he records «دفعت الكارت», which is a transfer and lowers the debt. The charge is still visible on the card (this month's installment charges) and in the installment's progress.
- **Installments on a card.** An installment can be linked to a card plus a start month (the month of the next unpaid installment). On the first open of each new month the app posts that month's charge on the card as a paid expense in the category "التزامات", so the card's debt grows by itself. The list of posted months lives in the installment record's `payload.posted`, which keeps posting idempotent; the unique index on `expenses.auto_key` is a second guard. A card-linked installment has no manual "سجّل شهر" button, so the month is never counted twice.
- **Paying the card.** "دفعت الكارت" records a transfer from the chosen account to the card for the exact amount paid, which lowers the debt by that amount. A card payment is not spending, so it does not appear in the month's expenses.

## Incoming transfer SMS (APK v1.6, Dec 31, 2026)

The Android shell now reads a message that reports money coming in (incoming transfer, deposit, salary) as an income draft instead of dropping it. The income check runs before the spending words, so a message containing «تحويل» plus an amount can never become an expense: either it is an income draft (when it names money coming in) or it is dropped. Refunds, reversals and cancellations are still ignored. The prompt asks «وصلك كده؟», shows the amount and who sent it, and saves `masrofy_records` kind `income` with the account the money landed in, which raises that account's balance and is not counted as spending. An APK update (v1.6) is required for this; the web app alone cannot read SMS.
