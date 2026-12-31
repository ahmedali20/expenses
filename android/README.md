# مصاريفي Android shell

A thin WebView shell around https://ahmedali20.github.io/expenses/ plus on-device SMS detection.
Nothing from a message leaves the phone: the shell parses spending SMS locally, keeps drafts in
app-private storage and shows a prompt. Only the amount, category, wallet and note the user confirms
are written, through the web app's normal Supabase path.

## What it does
- `SmsReceiver` listens for `SMS_RECEIVED` (and `READ_SMS` for the optional 3-day backfill scan).
- `SmsParser` recognises Egyptian bank / Vodafone Cash / InstaPay / card alerts, pulls the amount,
  merchant, card last4 and time, and drops OTPs, promotions, balance-only messages, refunds and
  cancellations. Money coming in (an incoming transfer, a deposit, a salary) becomes an `income`
  draft, checked before the spending words, so an incoming transfer can never be filed as an expense.
- `Notifier` posts one high-priority notification per detected spend with «أيوه، سجّله» / «لأ».
- The web app shows the confirmation sheet (`assets/sms.js`); only «أيوه، سجّله» writes the expense,
  and «أيوه، سجّله دخل» writes the income on the account the money landed in.
  «لأ» dismisses it and the message id is remembered so it is never asked again.
- Settings → «رسائل المصاريف» explains what is read, shows the permission state and turns it off.

## Build
Requires JDK 17, Android SDK build-tools 34 and platform 34.

    KSPW=<keystore password> ./build.sh

`build.sh` runs aapt2 → javac → d8 → zipalign → apksigner and prints the signing certificate.
The keystore must be the one the published APKs were signed with (`expenses`, CN=Ahmed Ali), or
Android refuses to install the update over the installed app.

Parser tests (plain JVM, no Android needed):

    javac -encoding UTF-8 -d /tmp/ptest src/com/ahmed/masrofy/SmsParser.java test/ParserTest.java
    java -cp /tmp/ptest ParserTest
