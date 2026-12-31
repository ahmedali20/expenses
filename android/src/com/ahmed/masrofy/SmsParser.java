package com.ahmed.masrofy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Turns an Egyptian spending SMS into a draft expense. Pure Java, no Android deps. */
public final class SmsParser {

    public static final class Draft {
        public final String id, sender, bank, last4, source, merchant, date, time, kind;
        public final double amount;
        public final long ts;

        Draft(String id, String sender, String bank, String last4, String source, String merchant,
              String date, String time, double amount, long ts, String kind) {
            this.id = id; this.sender = sender; this.bank = bank; this.last4 = last4;
            this.source = source; this.merchant = merchant; this.date = date; this.time = time;
            this.amount = amount; this.ts = ts; this.kind = kind;
        }

        public String toJson() {
            StringBuilder b = new StringBuilder(200);
            b.append('{')
             .append("\"id\":").append(q(id)).append(',')
             .append("\"sender\":").append(q(sender)).append(',')
             .append("\"bank\":").append(q(bank)).append(',')
             .append("\"last4\":").append(q(last4)).append(',')
             .append("\"source\":").append(q(source)).append(',')
             .append("\"merchant\":").append(q(merchant)).append(',')
             .append("\"kind\":").append(q(kind)).append(',')
             .append("\"date\":").append(q(date)).append(',')
             .append("\"time\":").append(q(time)).append(',')
             .append("\"ts\":").append(ts).append(',')
             .append("\"amount\":").append(amount)
             .append('}');
            return b.toString();
        }

        public String summary() {
            StringBuilder s = new StringBuilder();
            s.append(trim(amount)).append(" ج.م");
            if (bank != null && !bank.isEmpty()) s.append(" · ").append(bank);
            if (last4 != null && !last4.isEmpty()) s.append(' ').append(last4);
            if (merchant != null && !merchant.isEmpty()) s.append(" · ").append(merchant);
            return s.toString();
        }
    }

    static String q(String s) {
        if (s == null) return "null";
        StringBuilder b = new StringBuilder(s.length() + 8).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    static String trim(double v) {
        if (v == Math.rint(v)) return String.valueOf((long) v);
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static final String[] REJECT_OTP = {
            "otp", "كود", "رمز", "تحقق", "verification", "verify code", "password", "كلمة المرور",
            "لا تشارك", "do not share", "لا تفصح", "confirmation code", "code is", "الرمز السري"
    };
    private static final String[] REJECT_PROMO = {
            "عرض", "عروض", "تخفيض", "offer", "promo", "discount", "نقاط", "points", "كاش باك",
            "cashback", "فوز", "prize", "اشترك", "subscribe", "حملة", "خصم خاص", "هدية",
            "تمنحك", "بخصم", "بـ %", "% off"
    };
    /** Money back or a cancelled transaction: neither a purchase nor new income. */
    private static final String[] REJECT_NOTE = {
            "استرداد", "refund", "مرتجع", "reversal", "تم إلغاء", "تم الغاء", "الغاء العملية", "عكس العملية"
    };
    /** Money coming in. Checked before SPEND, so an incoming transfer is never a purchase. */
    private static final String[] INCOME = {
            "راتب", "مرتب", "salary", "إيداع", "ايداع", "deposit", "دائن", "credit to",
            "تم استلام", "استلمت", "تم إضافة", "تم اضافة", "أضيف", "اضيف", "حوالة",
            "وارد", "incoming", "إليك", "إلى حسابك", "الى حسابك", " لك ", "لكم"
    };
    private static final String[] SPEND = {
            "شراء", "تم الشراء", "خصم", "تم خصم", "دفع", "تم الدفع", "سحب", "تم السحب", "purchase",
            "spent", "debit", "payment", "paid", "withdrawal", "pos ", " atm", "تم تحويل", "حولت",
            "تم سداد", "سداد"
    };
    private static final String[] BALANCE_WORDS = {
            "رصيد", "balance", "متاح", "available", "المتبقي", "remaining", "الرصيد"
    };

    private static final Pattern AMOUNT_CURRENCY = Pattern.compile(
            "(\\d{1,7}(?:[.,]\\d{1,2})?)\\s*(?:ج\\.?\\s?م|جنيه|جنيها|جنيهًا|egp|e\\.?g\\.?p|l\\.?e\\b|le\\b)");
    private static final Pattern CURRENCY_AMOUNT = Pattern.compile(
            "(?:egp|l\\.?e|le|ج\\.?م)\\s*(\\d{1,7}(?:[.,]\\d{1,2})?)");
    private static final Pattern AMOUNT_AFTER_WORD = Pattern.compile(
            "(?:بمبلغ|بقيمة|مبلغ|amount of|amount|of)\\s*(\\d{1,7}(?:[.,]\\d{1,2})?)");
    private static final Pattern[] LAST4S = {
            Pattern.compile("(?:ending|ينتهي|تنتهي|المنتهية|المنتهي|last\\s*4|last\\s*four)\\s*(?:with|in|ب)?\\s*\\*{0,4}\\s*(\\d{4})\\b", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\*{2,}\\s*(\\d{4})\\b"),
            Pattern.compile("(?:بطاقة|card)\\s*(?:رقم|no\\.?|number)?\\s*\\*{0,4}\\s*(\\d{4})\\b", Pattern.CASE_INSENSITIVE)
    };
    private static final Pattern DATEISH = Pattern.compile("\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}|\\d{1,2}:\\d{2}");

    private static final String[][] BANKS = {
            {"فودافون\\s*كاش|vodafone\\s*cash|vcash", "فودافون كاش"},
            {"اتصالات\\s*كاش|etisalat\\s*cash", "اتصالات كاش"},
            {"أورنج\\s*كاش|اورنج\\s*كاش|orange\\s*cash", "أورنج كاش"},
            {"إنستاباي|انستاباي|instapay", "إنستاباي"},
            {"البنك التجاري الدولي|commercial international bank|\\bcib\\b", "CIB"},
            {"البنك الأهلي|الاهلي المصري|national bank of egypt|\\bnbe\\b", "NBE"},
            {"بنك مصر|banque misr", "بنك مصر"},
            {"بنك القاهرة|banque du caire", "بنك القاهرة"},
            {"\\bqnb\\b|قطر الوطني", "QNB"},
            {"\\bhsbc\\b", "HSBC"},
            {"\\badib\\b|أبو ظبي الإسلامي|ابو ظبي الاسلامي", "ADIB"},
            {"alexbank|بنك الإسكندرية|بنك الاسكندرية", "AlexBank"},
            {"بنك فيصل|faisal", "بنك فيصل"},
            {"العربي الأفريقي|العربي الافريقي|\\baaib\\b", "AAIB"},
            {"كريدي أجريكول|كريدي اجريكول|credit agricole", "Credit Agricole"},
            {"\\bmeeza\\b|ميزة", "Meeza"},
            {"\\bvalu\\b|فاليو", "valU"},
            {"\\btelda\\b|تيلدا", "Telda"},
            {"البنك الزراعي|agricultural bank", "البنك الزراعي"},
            {"بنك التنمية الصناعية|\\bedbe\\b", "EDBE"},
            {"\\bmidbank\\b|البنك المصري المتحد", "MIDBANK"},
            {"\\bsuez canal bank\\b|قناة السويس", "Suez Canal Bank"},
    };

    public static Draft parse(String sender, String body, long ts) {
        if (body == null) return null;
        String n = normalize(body);
        String low = n.toLowerCase(Locale.ROOT);
        if (low.trim().isEmpty()) return null;
        if (containsAny(low, REJECT_OTP)) return null;
        if (containsAny(low, REJECT_PROMO)) return null;
        if (containsAny(low, REJECT_NOTE)) return null;

        double amount = extractAmount(n, low);
        if (!(amount > 0)) return null;

        boolean income = containsAny(low, INCOME);
        if (!income && !containsAny(low, SPEND)) return null;

        String last4 = "";
        for (Pattern p : LAST4S) {
            Matcher l4 = p.matcher(n);
            if (l4.find()) { last4 = l4.group(1); break; }
        }

        String bank = null, source = "card";
        for (String[] b : BANKS) {
            if (Pattern.compile(b[0], Pattern.CASE_INSENSITIVE).matcher(n).find()) {
                bank = b[1];
                if (bank.contains("كاش") || bank.equals("valU") || bank.equals("Telda")) source = "wallet";
                if (bank.equals("إنستاباي")) source = "instapay";
                break;
            }
        }
        if (bank == null) bank = cleanSender(sender);

        String merchant = income ? incomeLabel(n) : extractMerchant(n);
        Date when = new Date(ts > 0 ? ts : System.currentTimeMillis());
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(when);
        String time = new SimpleDateFormat("HH:mm", Locale.US).format(when);
        String id = hash(sender + "|" + body + "|" + ts);
        return new Draft(id, cleanSender(sender), bank, last4, source,
                merchant == null ? "" : merchant, date, time, amount, ts,
                income ? "income" : "expense");
    }

    private static String cleanSender(String sender) {
        if (sender == null) return "";
        String s = sender.replaceAll("^\\+?\\d{2,4}", "").trim();
        if (s.length() > 40) s = s.substring(0, 40);
        return s;
    }

    private static boolean containsAny(String hay, String[] needles) {
        for (String x : needles) if (hay.contains(x)) return true;
        return false;
    }

    static String normalize(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0660 && c <= 0x0669) c = (char) ('0' + (c - 0x0660));
            else if (c >= 0x06F0 && c <= 0x06F9) c = (char) ('0' + (c - 0x06F0));
            else if (c == '\u066B') c = '.';
            else if (c == '\u066C' || c == '\u060C') c = ',';
            else if (c == '\u0640' || (c >= 0x064B && c <= 0x0652)) continue;
            b.append(c);
        }
        String out = b.toString().replaceAll("\\s+", " ").trim();
        // drop thousands separators so 1,299.99 is read as one number
        return out.replaceAll("(?<=\\d)[,](?=\\d{3}\\b)", "");
    }

    private static double extractAmount(String n, String low) {
        Double best = null;
        Matcher a = AMOUNT_CURRENCY.matcher(low);
        while (a.find()) {
            double v = num(a.group(1));
            if (!(v > 0)) continue;
            String before = low.substring(Math.max(0, a.start() - 24), a.start());
            if (containsAny(before, BALANCE_WORDS)) continue;
            if (DATEISH.matcher(before).find()) continue;
            if (best == null) best = v;
        }
        if (best == null) {
            Matcher c = CURRENCY_AMOUNT.matcher(low);
            while (c.find()) {
                double v = num(c.group(1));
                if (v > 0) { best = v; break; }
            }
        }
        if (best == null) {
            Matcher w = AMOUNT_AFTER_WORD.matcher(low);
            while (w.find()) {
                double v = num(w.group(1));
                if (!(v > 0)) continue;
                String before = low.substring(Math.max(0, w.start() - 24), w.start());
                if (containsAny(before, BALANCE_WORDS)) continue;
                best = v;
                break;
            }
        }
        return best == null ? 0 : best;
    }

    private static double num(String s) {
        try { return Double.parseDouble(s.replace(',', '.')); } catch (Exception e) { return 0; }
    }

    private static final Pattern MERCHANT_EN = Pattern.compile(
            "\\b(?:at|to)\\s+([A-Za-z0-9][A-Za-z0-9 &'\\-_.]{1,40})");
    private static final Pattern MERCHANT_AR = Pattern.compile(
            "(?:لدى|لدي|في|عند|إلى|الى|(?<![\\u0600-\\u06FF])ل)\\s+([\\u0600-\\u06FF0-9A-Za-z][\\u0600-\\u06FF0-9A-Za-z &'\\-_.]{1,40})");

    private static final Pattern FROM_NAME = Pattern.compile(
            "(?:من|from)\\s+([\\u0600-\\u06FFA-Za-z0-9][\\u0600-\\u06FFA-Za-z0-9 &'\\-_.]{1,40})");

    /** Who the money came from, or "راتب" for a salary deposit. Empty when unknown. */
    private static String incomeLabel(String n) {
        String low = n.toLowerCase(Locale.ROOT);
        if (low.contains("راتب") || low.contains("مرتب") || low.contains("salary")) return "راتب";
        String m = firstMerchant(FROM_NAME, n);
        if (m == null) return "";
        String c = cleanName(m);
        if (c != null) return c;
        // a wallet transfer often names the sender by phone number only
        String head = m.split("\\s+")[0].replaceAll("[^0-9+]", "");
        return head.length() >= 8 ? head : "";
    }

    private static String extractMerchant(String n) {
        String m = firstMerchant(MERCHANT_EN, n);
        if (m == null) m = firstMerchant(MERCHANT_AR, n);
        if (m == null) return null;
        return cleanName(m);
    }

    private static String cleanName(String m) {
        m = m.replaceAll("(?i)\\s+(?:on|بتاريخ|card|ending|ببطاقة|شكرا|thanks|transaction)\\b.*$", "");
        m = m.replaceAll("(?i)\\s*(?:رصيد|الرصيد|المتاح|available|balance|remaining|تقدر|يمكنك|للتواصل|للاستفسار|تاريخ|الساعة|رقم العملية|رقم العمليه|\\bref\\b).*$", "");
        m = m.replaceAll("[\\s.,;:\\-]+$", "").trim();
        if (m.length() < 2) return null;
        if (m.matches("\\d+")) return null;
        if (m.length() > 42) m = m.substring(0, 42).trim();
        return m;
    }

    private static String firstMerchant(Pattern p, String n) {
        Matcher m = p.matcher(n);
        while (m.find()) {
            String cand = m.group(1).trim();
            if (cand.length() >= 2 && !cand.matches("(?i)(your|the|card|account|البطاقة|الحساب)")) return cand;
        }
        return null;
    }

    static String hash(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 8; i++) b.append(String.format(Locale.ROOT, "%02x", d[i]));
            return b.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }

    private SmsParser() {}
}
