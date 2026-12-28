package com.jurassicpay;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses DonutSMP /pay, /sell, and buy chat messages.
 */
public final class PaymentParser {
    private PaymentParser() {}

    private static final Pattern PAID_YOU = Pattern.compile(
            "^([.\\w]{1,32}) paid you (\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z]))\\s*$");
    private static final Pattern YOU_PAID = Pattern.compile(
            "^You paid ([.\\w]{1,32}) (\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z]))(.*)$");
    private static final Pattern PAY_COMMAND = Pattern.compile(
            "^/?pay\\s+(\\S+)\\s+(\\S+)\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern SOLD = Pattern.compile(
            "(?i)(?:\\bsold\\b|\\bearned\\b.*?\\bsell).*?\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KMBT]?)(?![A-Za-z])");
    private static final Pattern SELL_COMMAND = Pattern.compile(
            "^/?sell(?:all|hand|gui)?(?:\\s.*)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BAL_COMMAND = Pattern.compile(
            "^/?(?:bal|balance|money|econ)(?:\\s.*)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BALANCE_MSG = Pattern.compile(
            "(?i)(?:your\\s+balance\\s+is|your\\s+money\\s+is|you\\s+have|balance|money|bal)[^0-9$]{0,12}\\$?\\s*([0-9][0-9.,]*\\s*[kKmMbBtT]?)(?![A-Za-z])");
    private static final Pattern BARE_BALANCE_MSG = Pattern.compile(
            "^\\s*\\$\\s*([0-9][0-9.,]*\\s*[kKmMbBtT]?)(?![A-Za-z])\\s*[.!]?\\s*$");
    private static final Pattern ACTIONBAR_PLUS_MONEY = Pattern.compile(
            "^\\s*\\+\\s*\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z])\\s*$");
    private static final Pattern ACTIONBAR_MINUS_MONEY = Pattern.compile(
            "^\\s*-\\s*\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z])\\s*$");
    private static final Pattern BUY_COMMAND = Pattern.compile(
            "^/?(?:ah|auction|auctionhouse|shop|buy|order|orders)(?:\\s.*)?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BOUGHT = Pattern.compile(
            "(?i)(?:you\\s+(?:bought|purchased)|successfully\\s+(?:bought|purchased)|\\bbought\\b|\\bpurchased\\b)\\s+(.+?)\\s+for\\s+\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z])");
    private static final Pattern SPENT_ON = Pattern.compile(
            "(?i)you\\s+spent\\s+\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z])\\s+(?:on|for|buying|ordering)\\s+(.+)");
    private static final Pattern YOU_ORDERED = Pattern.compile(
            "(?i)(?:you\\s+(?:ordered|placed\\s+an?\\s+order(?:\\s+(?:for|of))?|created\\s+an?\\s+order(?:\\s+(?:for|of))?)|^order\\s+(?:placed|created)(?:\\s+for)?|^ordered)\\s+(.+?)\\s+(?:for|costing|at|totaling)\\s+\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z])");
    private static final Pattern PAID_FOR_ORDER = Pattern.compile(
            "(?i)you\\s+(?:paid|spent)\\s+\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z])\\s+(?:for|on|to)\\s+(?:an?\\s+)?order\\b(?:\\s+(?:for|of)\\s+(.+))?");
    private static final Pattern ORDER_FULFILLED_SELL = Pattern.compile(
            "(?i)you\\s+(?:delivered|fulfilled|filled)\\b.*?\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z])");

    private static final Pattern INCOMING_ORDER = Pattern.compile(
            "(?i)^([.\\w]{1,32})\\s+(?:ordered\\s+you|placed\\s+an?\\s+order\\s+(?:with\\s+you\\s+)?for|created\\s+an?\\s+order\\s+(?:with\\s+you\\s+)?for|delivered\\s+you)\\s+(.+?)(?:\\s+for\\s+\\$\\s?(\\d[\\d,]*(?:\\.\\d+)?)\\s?([KkMmBbTt]?)(?![A-Za-z]))?\\s*[.!]?$");

    public record Payment(boolean incoming, String player, BigDecimal amount, String rawAmount) {}
    public record PayCmd(String player, BigDecimal amount, String rawAmount) {}
    public record MarketEvent(boolean isSell, String item, BigDecimal amount) {}
    public record IncomingOrder(String player, String type, BigDecimal amount) {}

    public static Payment parsePayment(String rawMessage) {
        if (rawMessage == null) return null;
        String clean = normalizeText(rawMessage).trim();

        Matcher mIn = PAID_YOU.matcher(clean);
        if (mIn.matches()) {
            BigDecimal amt = Money.parse(mIn.group(3), mIn.group(4));
            if (amt != null) return new Payment(true, mIn.group(1), amt, mIn.group(2));
        }

        Matcher mOut = YOU_PAID.matcher(clean);
        if (mOut.matches()) {
            BigDecimal amt = Money.parse(mOut.group(3), mOut.group(4));
            if (amt != null) return new Payment(false, mOut.group(1), amt, mOut.group(2));
        }
        return null;
    }

    /** Matches chat messages where another player orders an Elytra or Dragon Head from you. */
    public static IncomingOrder parseIncomingOrder(String rawMessage) {
        if (rawMessage == null) return null;
        String clean = normalizeText(rawMessage).trim();
        Matcher m = INCOMING_ORDER.matcher(clean);
        if (!m.matches()) return null;
        String player = m.group(1);
        String itemText = m.group(2).toLowerCase(java.util.Locale.ROOT);
        String type;
        if (itemText.contains("ely")) {
            type = "Ely Arrow";
        } else if (itemText.contains("dragon") || itemText.contains("drag")) {
            type = "Dragon Head";
        } else {
            return null;
        }
        BigDecimal amt = BigDecimal.ZERO;
        if (m.group(3) != null) {
            BigDecimal parsed = Money.parse(m.group(3), m.group(4) == null ? "" : m.group(4));
            if (parsed != null && parsed.signum() > 0) amt = parsed;
        }
        return new IncomingOrder(player, type, amt);
    }

    public static PayCmd parsePayCommand(String command) {
        if (command == null) return null;
        Matcher m = PAY_COMMAND.matcher(command.trim());
        if (!m.matches()) return null;
        BigDecimal amt = Money.parseCompact(m.group(2));
        if (amt == null || amt.signum() <= 0) return null;
        return new PayCmd(m.group(1), amt, m.group(2));
    }

    public static MarketEvent parseMarket(String rawMessage) {
        if (rawMessage == null) return null;
        String clean = normalizeText(rawMessage).trim();

        Matcher mSell = SOLD.matcher(clean);
        if (mSell.find()) {
            BigDecimal amt = Money.parse(mSell.group(1), mSell.group(2));
            if (amt != null && amt.signum() > 0) return new MarketEvent(true, "Items", amt);
        }

        Matcher mBuy = BOUGHT.matcher(clean);
        if (mBuy.find()) {
            BigDecimal amt = Money.parse(mBuy.group(2), mBuy.group(3));
            if (amt != null && amt.signum() > 0) return new MarketEvent(false, mBuy.group(1).trim(), amt);
        }

        Matcher mOrderSell = ORDER_FULFILLED_SELL.matcher(clean);
        if (mOrderSell.find()) {
            BigDecimal amt = Money.parse(mOrderSell.group(1), mOrderSell.group(2));
            if (amt != null && amt.signum() > 0) return new MarketEvent(true, "Order", amt);
        }

        Matcher mOrdered = YOU_ORDERED.matcher(clean);
        if (mOrdered.find()) {
            BigDecimal amt = Money.parse(mOrdered.group(2), mOrdered.group(3));
            if (amt != null && amt.signum() > 0) return new MarketEvent(false, "Order: " + mOrdered.group(1).trim(), amt);
        }

        Matcher mPaidOrder = PAID_FOR_ORDER.matcher(clean);
        if (mPaidOrder.find()) {
            BigDecimal amt = Money.parse(mPaidOrder.group(1), mPaidOrder.group(2));
            String item = mPaidOrder.group(3) != null ? "Order: " + mPaidOrder.group(3).trim() : "Order";
            if (amt != null && amt.signum() > 0) return new MarketEvent(false, item, amt);
        }

        Matcher mSpent = SPENT_ON.matcher(clean);
        if (mSpent.find()) {
            BigDecimal amt = Money.parse(mSpent.group(1), mSpent.group(2));
            if (amt != null && amt.signum() > 0) return new MarketEvent(false, mSpent.group(3).trim(), amt);
        }
        return null;
    }

    public static boolean isSellCommand(String command) {
        return command != null && SELL_COMMAND.matcher(command.trim()).matches();
    }

    public static boolean isBuyCommand(String command) {
        return command != null && BUY_COMMAND.matcher(command.trim()).matches();
    }

    public static MarketEvent parseActionBarSell(String rawMessage) {
        if (rawMessage == null) return null;
        String clean = normalizeText(rawMessage).trim();
        MarketEvent explicit = parseMarket(clean);
        if (explicit != null && explicit.isSell()) return explicit;
        Matcher mPlus = ACTIONBAR_PLUS_MONEY.matcher(clean);
        if (mPlus.matches()) {
            BigDecimal amt = Money.parse(mPlus.group(1), mPlus.group(2));
            if (amt != null && amt.signum() > 0) return new MarketEvent(true, "Sell", amt);
        }
        return null;
    }

    public static MarketEvent parseActionBarBuy(String rawMessage) {
        if (rawMessage == null) return null;
        String clean = normalizeText(rawMessage).trim();
        MarketEvent explicit = parseMarket(clean);
        if (explicit != null && !explicit.isSell()) return explicit;
        Matcher mMinus = ACTIONBAR_MINUS_MONEY.matcher(clean);
        if (mMinus.matches()) {
            BigDecimal amt = Money.parse(mMinus.group(1), mMinus.group(2));
            if (amt != null && amt.signum() > 0) return new MarketEvent(false, "Shop/AH/Order", amt);
        }
        return null;
    }

    public static boolean isBalCommand(String command) {
        return command != null && BAL_COMMAND.matcher(command.trim()).matches();
    }

    public static BigDecimal parseBalance(String rawMessage, boolean allowBareMoney) {
        if (rawMessage == null) return null;
        String clean = normalizeText(rawMessage).trim();
        Matcher m = BALANCE_MSG.matcher(clean);
        if (m.find()) {
            String token = m.group(1).replaceAll("[.,]+$", "").replace(" ", "");
            BigDecimal parsed = Money.parseCompact(token);
            if (parsed != null && parsed.signum() >= 0) return parsed;
        }
        if (allowBareMoney) {
            Matcher bm = BARE_BALANCE_MSG.matcher(clean);
            if (bm.matches()) {
                String token = bm.group(1).replaceAll("[.,]+$", "").replace(" ", "");
                BigDecimal parsed = Money.parseCompact(token);
                if (parsed != null && parsed.signum() >= 0) return parsed;
            }
            // Fallback right after /bal: capture first $amount in the server reply
            Matcher dm = Pattern.compile("\\$\\s*([0-9][0-9.,]*\\s*[kKmMbBtT]?)(?![A-Za-z])").matcher(clean);
            if (dm.find()) {
                String token = dm.group(1).replaceAll("[.,]+$", "").replace(" ", "");
                BigDecimal parsed = Money.parseCompact(token);
                if (parsed != null && parsed.signum() >= 0) return parsed;
            }
        }
        return null;
    }

    /** Matches a DonutSMP scoreboard sidebar balance line even if it uses small-caps or just "$1.2B". */
    public static BigDecimal parseScoreboardBalance(String rawLine) {
        if (rawLine == null) return null;
        String clean = normalizeText(rawLine).trim();
        BigDecimal explicit = parseBalance(clean, false);
        if (explicit != null) return explicit;
        String lower = clean.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("shard") || lower.contains("kill") || lower.contains("death")
                || lower.contains("ping") || lower.contains("team") || lower.contains("price")
                || lower.contains("cost") || lower.contains("worth") || lower.contains("sell")
                || lower.contains("playtime") || lower.contains("time") || lower.contains("online")) {
            return null;
        }
        Matcher dm = Pattern.compile("\\$\\s*([0-9][0-9.,]*\\s*[kKmMbBtT]?)(?![A-Za-z])").matcher(clean);
        if (dm.find()) {
            String token = dm.group(1).replaceAll("[.,]+$", "").replace(" ", "");
            BigDecimal parsed = Money.parseCompact(token);
            if (parsed != null && parsed.signum() >= 0) return parsed;
        }
        return null;
    }

    /** Strips Minecraft § formatting codes and converts Unicode small-caps (common on DonutSMP) to ASCII. */
    public static String normalizeText(String s) {
        if (s == null) return "";
        String stripped = stripCodes(s);
        StringBuilder sb = new StringBuilder(stripped.length());
        for (int i = 0; i < stripped.length(); i++) {
            char c = stripped.charAt(i);
            sb.append(switch (c) {
                case 'ᴀ' -> 'a'; case 'ʙ' -> 'b'; case 'ᴄ' -> 'c'; case 'ᴅ' -> 'd';
                case 'ᴇ' -> 'e'; case 'ꜰ' -> 'f'; case 'ɢ' -> 'g'; case 'ʜ' -> 'h';
                case 'ɪ' -> 'i'; case 'ᴊ' -> 'j'; case 'ᴋ' -> 'k'; case 'ʟ' -> 'l';
                case 'ᴍ' -> 'm'; case 'ɴ' -> 'n'; case 'ᴏ' -> 'o'; case 'ᴘ' -> 'p';
                case 'ǫ' -> 'q'; case 'ʀ' -> 'r'; case 'ꜱ' -> 's'; case 'ᴛ' -> 't';
                case 'ᴜ' -> 'u'; case 'ᴠ' -> 'v'; case 'ᴡ' -> 'w'; case 'ʏ' -> 'y';
                case 'ᴢ' -> 'z';
                default -> c;
            });
        }
        return sb.toString();
    }

    public static String stripCodes(String s) {
        return s.replaceAll("§[0-9A-FK-ORa-fk-or]", "");
    }
}
