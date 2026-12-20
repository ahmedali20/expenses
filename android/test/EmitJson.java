import com.ahmed.masrofy.SmsParser;

public class EmitJson {
    public static void main(String[] a) {
        long ts = 1797871320000L;
        SmsParser.Draft card = SmsParser.parse("CIB",
                "CIB: Purchase of EGP 185.50 at CARREFOUR on card ending 1234 on 20-12-26 18:42. Available balance EGP 5,000.00", ts);
        SmsParser.Draft wallet = SmsParser.parse("VodafoneCash",
                "فودافون كاش: تم دفع 50 جنيه لـ كشك فودافون. رصيدك الحالي 340 جنيه.", ts + 1380000L);
        System.out.println("[" + card.toJson() + "," + wallet.toJson() + "]");
    }
}
