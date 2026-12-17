# مصاريفي

An Arabic, RTL expense tracker. It uses the existing Supabase project and works in the existing Android WebView wrapper. Live user data is never bundled with the app. The separate signed-out demo uses temporary sample data and does not write to Supabase.

## Publishing phase 2

1. Keep a Git revision of the current Pages build. Back up the existing database before changing schema.
2. Run `supabase/phase-2.sql` in the **existing** expenses project's SQL editor. It is additive and transactional. It adds owner-scoped records and optional columns, without replacing the existing tables or changing existing rows. Test in a staging database built from the current schema if there is any doubt about prior schema changes.
3. Publish the contents of this branch to the existing GitHub Pages path. Keep the relative assets and manifest in the same locations. No separate build step is required.
4. Check the sign-in screen and the demo on Pages; then open the user's existing account in the Android app with the user. Verify existing expenses and accounts are visible before entering any new transaction. Check microphone and PWA behavior on the actual device before promising either to the user.

The phase 2 sections that need new tables do not allow writes if the schema has not been set up. The original accounts and expenses still work. A logged-in backup restores missing entries to the same account; it never overwrites existing entries and never restores the device PIN. The PIN is a local screen lock, not encryption or a substitute for OS or account security.

Receipt image recognition runs on device, using models served from the same origin; verify the extracted items before saving. Dashboard and reports count recorded paid and unpaid purchases and bill/installment payments. Transfers, savings contributions and savings-circle payments are not counted as expenses. The app uses an internet connection for sign-in and account data. No household sharing is included.
