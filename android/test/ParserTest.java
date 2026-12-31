import com.ahmed.masrofy.SmsParser;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ParserTest {
    static int pass = 0, fail = 0;

    static void ok(String name, String sender, String body, double amount, String bank, String last4, String merchant, String source) {
        long ts = 1797613729000L; // 2026-12-18 19:28 EET
        SmsParser.Draft d = SmsParser.parse(sender, body, ts);
        String why = "";
        if (amount <= 0) {
            if (d != null) why = "expected no draft, got " + d.toJson();
        } else if (d == null) {
            why = "expected a draft, got none";
        } else {
            if (Math.abs(d.amount - amount) > 0.001) why += " amount=" + d.amount + " want " + amount + ";";
            if (bank != null && !bank.equals(d.bank)) why += " bank=" + d.bank + " want " + bank + ";";
            if (last4 != null && !last4.equals(d.last4)) why += " last4=" + d.last4 + " want " + last4 + ";";
            if (merchant != null && !merchant.equals(d.merchant)) why += " merchant=[" + d.merchant + "] want [" + merchant + "];";
            if (source != null && !source.equals(d.source)) why += " source=" + d.source + " want " + source + ";";
        }
        if (why.isEmpty()) {
            pass++;
            System.out.printf("PASS  %-28s %s%n", name, d == null ? "(ignored)" : d.summary() + " [" + d.source + "] " + d.date + " " + d.time);
        } else {
            fail++;
            System.out.printf("FAIL  %-28s %s%n      body: %s%n", name, why, body);
        }
    }


    static void okIncome(String name, String sender, String body, double amount, String bank, String who) {
        long ts = 1797613729000L;
        SmsParser.Draft d = SmsParser.parse(sender, body, ts);
        String why = "";
        if (d == null) why = "expected an income draft, got none";
        else {
            if (!"income".equals(d.kind)) why += " kind=" + d.kind + " want income;";
            if (Math.abs(d.amount - amount) > 0.001) why += " amount=" + d.amount + " want " + amount + ";";
            if (bank != null && !bank.equals(d.bank)) why += " bank=" + d.bank + " want " + bank + ";";
            if (who != null && !who.equals(d.merchant)) why += " who=[" + d.merchant + "] want [" + who + "];";
        }
        if (why.isEmpty()) {
            pass++;
            System.out.printf("PASS  %-28s %s%n", name, d.summary() + " [income]");
        } else {
            fail++;
            System.out.printf("FAIL  %-28s %s%n      body: %s%n", name, why, body);
        }
    }

    public static void main(String[] a) {
        // --- real spending messages ---
        ok("CIB card purchase EN", "CIB",
                "CIB: Purchase of EGP 250.00 at CARREFOUR on card ending 1234 on 18-12-26 19:45. Available balance EGP 5,000.00",
                250.00, "CIB", "1234", "CARREFOUR", "card");
        ok("NBE arabic debit", "NBE",
                "البنك الأهلي: تم خصم مبلغ ١٨٥٫٥٠ جنيه من بطاقتك المنتهية بـ ٤٣٢١ لدى أوبر. رصيدك المتاح ١٢٬٤٠٠ جنيه",
                185.50, "NBE", "4321", "أوبر", "card");
        ok("Banque Misr arabic", "BanqueMisr",
                "بنك مصر: شراء بمبلغ 120.00 ج.م لدى سوبر ماركت سيف، البطاقة 9876. الرصيد المتاح: 3,200 ج.م",
                120.00, "بنك مصر", "9876", "سوبر ماركت سيف", "card");
        ok("Vodafone Cash pay", "VodafoneCash",
                "فودافون كاش: تم دفع 50 جنيه لـ كشك فودافون. رصيدك الحالي 340 جنيه.",
                50.00, "فودافون كاش", null, "كشك فودافون", "wallet");
        ok("InstaPay outgoing", "InstaPay",
                "InstaPay: تم تحويل 500 جنيه من محفظتك إلى محمد أحمد. رقم العملية 123456",
                500.00, "إنستاباي", null, "محمد أحمد", "instapay");
        ok("QNB card EN 1299.99", "QNB",
                "QNB: Debit card transaction EGP 1,299.99 at AMAZON on 12/12/26 21:03 card ending 5678",
                1299.99, "QNB", "5678", "AMAZON", "card");
        ok("HSBC spent EN", "HSBC",
                "HSBC: You spent EGP 75.00 at UBER on your card ending 2222",
                75.00, "HSBC", "2222", "UBER", "card");
        ok("Credit Agricole atm", "CreditAgricole",
                "كريدي أجريكول: تم سحب مبلغ ١٬٢٠٠ جنيه من بطاقتك المنتهية بـ ٣٣٣٣ لدى ATM مدينة نصر",
                1200.00, "Credit Agricole", "3333", "ATM مدينة نصر", "card");
        ok("CIB arabic purchase", "CIB",
                "CIB: تم الشراء بمبلغ 89.75 ج.م لدى مطعم أبو طارق ببطاقة تنتهي بـ 1234",
                89.75, "CIB", "1234", "مطعم أبو طارق", "card");
        ok("valU purchase", "valU",
                "valU: تم تسجيل عملية شراء بمبلغ 450 جنيه لدى نون. تقدر تسدد على 6 أقساط",
                450.00, "valU", null, "نون", "wallet");
        ok("Telda payment", "Telda",
                "Telda: Payment of EGP 32.50 at STARBUCKS card *1234",
                32.50, "Telda", "1234", "STARBUCKS", "wallet");
        ok("Orange Cash debit", "OrangeCash",
                "أورنج كاش: تم خصم 25 جنيه لشراء كارت شحن. رصيدك 100 جنيه",
                25.00, "أورنج كاش", null, null, "wallet");
        ok("Meeza purchase", "Meeza",
                "Meeza: Purchase EGP 640.00 at SPINNEYS card ending 8899",
                640.00, "Meeza", "8899", "SPINNEYS", "card");
        ok("balance after amount", "CIB",
                "CIB: تم خصم 185 جنيه من بطاقتك. رصيدك 1,240 جنيه",
                185.00, "CIB", null, null, "card");
        ok("banque du caire", "BDC",
                "بنك القاهرة: تم الدفع بمبلغ 310.25 جنيه لدى صيدلية العزبي ببطاقة تنتهي 4455",
                310.25, "بنك القاهرة", "4455", "صيدلية العزبي", "card");

        // --- things that must never become an expense ---
        ok("OTP EN", "CIB", "CIB: Your OTP for online purchase is 483921. Do not share it with anyone.", 0, null, null, null, null);
        ok("OTP AR", "CIB", "كود التحقق 5521 لشراء بمبلغ 300 جنيه. لا تشارك الكود.", 0, null, null, null, null);
        ok("promo offer", "Carrefour", "عرض خاص: خصم 50% على كل حاجة في كارفور لمدة 3 أيام", 0, null, null, null, null);
        ok("promo discount pct", "Vodafone", "خصم 30% على فاتورتك لو دفعت قبل يوم 20", 0, null, null, null, null);
        okIncome("salary", "NBE", "تم إيداع راتب شهر ديسمبر بمبلغ 25,000 جنيه في حسابك", 25000.00, "NBE", "راتب");
        ok("balance only", "CIB", "رصيدك الحالي 3,400 جنيه", 0, null, null, null, null);
        okIncome("incoming transfer", "InstaPay", "InstaPay: تم تحويل مبلغ 700 جنيه إليك من سارة. رصيدك 4,500", 700.00, "إنستاباي", "سارة");
        okIncome("incoming to account", "CIB", "CIB: تم تحويل مبلغ 1,500 جنيه إلى حسابك من شركة النور. رصيدك 9,000 جنيه", 1500.00, "CIB", "شركة النور");
        okIncome("vodafone cash in", "VodafoneCash", "فودافون كاش: تم استلام 250 جنيه من 01012345678. رصيدك 400 جنيه", 250.00, "فودافون كاش", "01012345678");
        okIncome("deposit added", "BanqueMisr", "بنك مصر: تم إضافة مبلغ 900 جنيه إلى حسابك. الرصيد المتاح 2,100 جنيه", 900.00, "بنك مصر", null);
        ok("refund", "Amazon", "تم استرداد مبلغ 120 جنيه من أمازون إلى بطاقتك", 0, null, null, null, null);
        ok("greeting", "Vodafone", "أهلاً بيك في فودافون", 0, null, null, null, null);
        ok("bill reminder", "Vodafone", "تذكير: فاتورتك يوم 20", 0, null, null, null, null);
        ok("cancelled txn", "CIB", "CIB: تم إلغاء العملية بمبلغ 400 جنيه على بطاقتك", 0, null, null, null, null);

        System.out.println();
        System.out.println("passed " + pass + " / " + (pass + fail));
        if (fail > 0) System.exit(1);
    }
}
