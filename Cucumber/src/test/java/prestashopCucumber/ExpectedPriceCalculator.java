package prestashopCucumber;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

/**
 * Calculates the expected final order total independently of the shop.
 *
 * The calculation is based only on the test data we configured in the PrestaShop
 * admin panel and on the pricing behaviour we observed during manual testing
 * (see README.md). It never reads prices from the web page.
 */
public final class ExpectedPriceCalculator {

    // ---- Test products (Catalog > Products) ----
    private static final String PRODUCT_WITH_SPECIFIC_PRICE = "Test Product B";
    private static final BigDecimal BASE_PRICE_TAX_EXCL = new BigDecimal("100");
    private static final BigDecimal PRICED_COMBINATION_IMPACT = new BigDecimal("20");
    private static final String BASE_COMBINATION_SIZE = "M";

    // ---- Discounts ----
    /** Specific price on Test Product B: 5% off. */
    private static final BigDecimal SPECIFIC_PRICE_FACTOR = discountFactor("5");
    /** Catalog price rule: 10% off from quantity 3. Replaces the specific price (they do not stack). */
    private static final BigDecimal QUANTITY_DISCOUNT_FACTOR = discountFactor("10");
    private static final int QUANTITY_DISCOUNT_MIN_QUANTITY = 3;
    /** VIP group discount: 15% off, built into the product price, stacks with the product discounts. */
    private static final BigDecimal VIP_GROUP_FACTOR = discountFactor("15");
    private static final String VIP_CUSTOMER_TYPE = "VIP";
    /** Cart rule (coupon SAVE20): 20% of the products total (tax incl.), not applied to shipping. */
    private static final BigDecimal COUPON_RATE = new BigDecimal("0.20");

    // ---- Tax rate by delivery country (International > Taxes > Tax Rules) ----
    private static final Map<String, BigDecimal> TAX_RATE_BY_COUNTRY = Map.of(
            "United Kingdom", new BigDecimal("0.07"),
            "Israel", new BigDecimal("0.14"));

    // ---- Shipping price by carrier and country (Shipping > Carriers). Shipping is not taxed. ----
    private static final Map<String, Map<String, BigDecimal>> SHIPPING_PRICE = Map.of(
            "Standard", Map.of("United Kingdom", new BigDecimal("10"), "Israel", new BigDecimal("20")),
            "Express", Map.of("United Kingdom", new BigDecimal("30"), "Israel", new BigDecimal("50")),
            "Click and collect", Map.of("United Kingdom", BigDecimal.ZERO));

    /** Prices are shown with 2 decimals; the shop rounds half up, on each cart line. */
    private static final int PRICE_SCALE = 2;

    private ExpectedPriceCalculator() {
    }

    /**
     * Returns the expected "Total (tax incl.)" of the order.
     *
     * @param customerType  "Guest", "Registered" or "VIP"
     * @param product       "Test Product A" or "Test Product B"
     * @param size          the chosen combination size ("M" is the base combination)
     * @param quantity      number of units in the cart
     * @param country       delivery country
     * @param carrier       chosen shipping method
     * @param couponApplied whether the coupon was entered in the cart
     */
    public static BigDecimal expectedTotal(String customerType, String product, String size, int quantity,
                                           String country, String carrier, boolean couponApplied) {
        BigDecimal productsTotal = productsTotalTaxIncl(customerType, product, size, quantity, country);
        BigDecimal couponDiscount = couponApplied ? round(productsTotal.multiply(COUPON_RATE)) : BigDecimal.ZERO;
        BigDecimal shipping = SHIPPING_PRICE.get(carrier).get(country);
        return productsTotal.subtract(couponDiscount).add(shipping);
    }

    /** Price of the cart line (unit price after discounts, with tax, times quantity), rounded once per line. */
    private static BigDecimal productsTotalTaxIncl(String customerType, String product, String size,
                                                   int quantity, String country) {
        BigDecimal unitPrice = BASE_COMBINATION_SIZE.equals(size)
                ? BASE_PRICE_TAX_EXCL
                : BASE_PRICE_TAX_EXCL.add(PRICED_COMBINATION_IMPACT);

        BigDecimal productDiscountFactor;
        if (quantity >= QUANTITY_DISCOUNT_MIN_QUANTITY) {
            productDiscountFactor = QUANTITY_DISCOUNT_FACTOR;
        } else if (PRODUCT_WITH_SPECIFIC_PRICE.equals(product)) {
            productDiscountFactor = SPECIFIC_PRICE_FACTOR;
        } else {
            productDiscountFactor = BigDecimal.ONE;
        }

        BigDecimal groupFactor = VIP_CUSTOMER_TYPE.equals(customerType) ? VIP_GROUP_FACTOR : BigDecimal.ONE;
        BigDecimal taxFactor = BigDecimal.ONE.add(TAX_RATE_BY_COUNTRY.get(country));

        return round(unitPrice
                .multiply(productDiscountFactor)
                .multiply(groupFactor)
                .multiply(taxFactor)
                .multiply(BigDecimal.valueOf(quantity)));
    }

    private static BigDecimal discountFactor(String percent) {
        return BigDecimal.ONE.subtract(new BigDecimal(percent).movePointLeft(2));
    }

    private static BigDecimal round(BigDecimal value) {
        return value.setScale(PRICE_SCALE, RoundingMode.HALF_UP);
    }
}
