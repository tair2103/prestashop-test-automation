package prestashopCucumber;

import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Step definitions for checkout.feature.
 * Each step drives the PrestaShop front office with Selenium (Chrome).
 * Cucumber creates a new instance of this class for every scenario, so the fields
 * below hold the choices made in the current scenario only.
 */
public class StepDefinitions {

    // ---- Shop under test ----
    private static final String SHOP_URL = "http://localhost:8080/";
    private static final String LOGIN_URL = SHOP_URL + "login";
    private static final String CART_URL = SHOP_URL + "cart?action=show";
    private static final String CHECKOUT_URL = SHOP_URL + "order";
    private static final String SEARCH_URL = SHOP_URL + "search?controller=search&s=";
    private static final Duration WAIT_TIMEOUT = Duration.ofSeconds(15);

    // ---- Customer accounts we created in the admin panel ----
    private static final Map<String, String> EMAIL_BY_CUSTOMER_TYPE = Map.of(
            "VIP", "regina@test.com",
            "Registered", "pub@prestashop.com");
    private static final Map<String, String> PASSWORD_BY_CUSTOMER_TYPE = Map.of(
            "VIP", "123456789",
            "Registered", "123456789");
    private static final String GUEST_CUSTOMER_TYPE = "Guest";
    private static final String GUEST_FIRST_NAME = "Guest";
    private static final String GUEST_LAST_NAME = "Tester";
    private static final String GUEST_EMAIL_DOMAIN = "@test.com";

    // ---- Delivery addresses used for each country ----
    private static final Map<String, String> STREET_BY_COUNTRY = Map.of(
            "United Kingdom", "10 Downing Street",
            "Israel", "1 Rothschild Boulevard");
    private static final Map<String, String> CITY_BY_COUNTRY = Map.of(
            "United Kingdom", "London",
            "Israel", "Tel Aviv");
    private static final Map<String, String> POSTCODE_BY_COUNTRY = Map.of(
            "United Kingdom", "SW1A 2AA",
            "Israel", "6688101");

    // ---- Database of the shop under test (SUT/prestashop/docker-compose.yml) ----
    private static final String DB_CONTAINER = "some-mysql";
    private static final String DB_NAME = "prestashop";
    private static final String DB_USER = "root";
    private static final String DB_PASSWORD = "admin";
    /** The backup we made after preparing the test data (relative to the Cucumber folder, where Maven runs). */
    private static final Path DB_BACKUP_FILE = Path.of("..", "Deliverables", "prestashop_db_backup.sql.gz");
    private static final Duration RESTORE_TIMEOUT = Duration.ofMinutes(3);

    /** Name of the cart rule as it is shown in the order summary. */
    private static final String COUPON_DISPLAY_NAME = "Coupon 20";

    private WebDriver driver;
    private WebDriverWait wait;

    // ---- Choices made in the current scenario (used to calculate the expected price) ----
    private String customerType;
    private String product;
    private String size;
    private int quantity;
    private String country;
    private String carrier;
    private boolean couponApplied;

    /**
     * Opens a fresh Chrome window before every scenario (a new browser means an empty guest cart).
     * Chrome's password manager is turned off, because its "change your password" pop-up
     * covers the page and blocks the test after logging in.
     */
    @Before
    public void openBrowser() {
        ChromeOptions options = new ChromeOptions();
        options.setExperimentalOption("prefs", Map.of(
                "credentials_enable_service", false,
                "profile.password_manager_enabled", false,
                "profile.password_manager_leak_detection", false));
        options.addArguments("--disable-features=PasswordLeakDetection");
        driver = new ChromeDriver(options);
        driver.manage().window().maximize();
        wait = new WebDriverWait(driver, WAIT_TIMEOUT);
        wait.ignoring(StaleElementReferenceException.class);
        wait.ignoring(ElementClickInterceptedException.class);
    }

    /** Closes the browser after every scenario. */
    @After
    public void closeBrowser() {
        if (driver != null) {
            driver.quit();
        }
    }

    // =====================================================================
    // Given
    // =====================================================================

    /**
     * Restores the shop database from our backup, so every scenario starts from the same
     * prepared test data (products, prices, discounts, customers, carriers and taxes).
     * The backup is unzipped here and sent to the mysql client inside the database container.
     */
    @Given("the store contains the prepared test data")
    public void theStoreContainsThePreparedTestData() throws IOException, InterruptedException {
        Process mysql = new ProcessBuilder(
                "docker", "exec", "-i", "-e", "MYSQL_PWD=" + DB_PASSWORD, DB_CONTAINER,
                "mysql", "--default-character-set=utf8", "-u" + DB_USER, DB_NAME)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.INHERIT)
                .start();

        try (InputStream backup = new GZIPInputStream(Files.newInputStream(DB_BACKUP_FILE));
             OutputStream mysqlInput = mysql.getOutputStream()) {
            backup.transferTo(mysqlInput);
        }

        boolean finished = mysql.waitFor(RESTORE_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        assertTrue(finished && mysql.exitValue() == 0, "Restoring the database from " + DB_BACKUP_FILE + " failed");
    }

    /** The shopper visits the store without logging in. */
    @Given("the shopper is a guest customer")
    public void theShopperIsAGuestCustomer() {
        customerType = GUEST_CUSTOMER_TYPE;
        driver.get(SHOP_URL);
    }

    /**
     * Logs in with the account of the given customer type ("Registered" or "VIP"),
     * then empties the cart that PrestaShop may have kept from an earlier visit.
     */
    @Given("the shopper is logged in as a {string} customer")
    public void theShopperIsLoggedInAs(String type) {
        customerType = type;
        driver.get(LOGIN_URL);
        WebElement loginForm = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("login-form")));
        loginForm.findElement(By.name("email")).sendKeys(EMAIL_BY_CUSTOMER_TYPE.get(type));
        loginForm.findElement(By.name("password")).sendKeys(PASSWORD_BY_CUSTOMER_TYPE.get(type));
        loginForm.findElement(By.id("submit-login")).click();
        wait.until(ExpectedConditions.presenceOfElementLocated(By.cssSelector("a.logout")));
        emptyCart();
    }

    // =====================================================================
    // When
    // =====================================================================

    /** Finds the product with the store search, chooses the size and quantity, and adds it to the cart. */
    @When("the shopper adds {int} units of {string} in size {string} to the cart")
    public void theShopperAddsProductToCart(int units, String productName, String productSize) {
        quantity = units;
        product = productName;
        size = productSize;

        driver.get(SEARCH_URL + URLEncoder.encode(productName, StandardCharsets.UTF_8));
        By productLink = By.xpath("//*[contains(@class,'product-title')]//a[normalize-space()='" + productName + "']");
        wait.until(ExpectedConditions.elementToBeClickable(productLink)).click();

        // Choosing another size reloads the price and "add to cart" part of the product page.
        // We wait until the old part is gone, otherwise the reload could reset the quantity we type next.
        By sizeSelect = By.cssSelector("select[name^='group']");
        WebElement sizeField = wait.until(ExpectedConditions.visibilityOfElementLocated(sizeSelect));
        String currentSize = new Select(sizeField).getFirstSelectedOption().getText().trim();
        if (!currentSize.equals(productSize)) {
            new Select(sizeField).selectByVisibleText(productSize);
            wait.until(ExpectedConditions.stalenessOf(sizeField));
            wait.until(d -> new Select(d.findElement(sizeSelect)).getFirstSelectedOption().getText().trim().equals(productSize));
        }

        // Changing the quantity can also reload part of the page (for example to show the quantity discount)
        typeInto(By.id("quantity_wanted"), String.valueOf(units));
        clickWhenReady(By.cssSelector("button[data-button-action='add-to-cart']"));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("blockcart-modal")));
    }

    /** Opens the cart page and enters the coupon code in the "Have a promo code?" box. */
    @When("the shopper applies the coupon code {string}")
    public void theShopperAppliesTheCouponCode(String couponCode) {
        driver.get(CART_URL);
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(".promo-code-button a, a.promo-code-button")))
                .click();
        WebElement codeInput = wait.until(ExpectedConditions.visibilityOfElementLocated(By.name("discount_name")));
        codeInput.sendKeys(couponCode);
        driver.findElement(By.cssSelector(".promo-code button[type='submit']")).click();
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.cssSelector(".block-promo"), COUPON_DISPLAY_NAME));
        couponApplied = true;
    }

    /** Checkout of a guest: personal information, delivery address, then the shipping method. */
    @When("the shopper checks out as a guest, delivering to {string} by {string}")
    public void theShopperChecksOutAsGuest(String deliveryCountry, String carrierName) {
        driver.get(CHECKOUT_URL);
        fillGuestPersonalInformation();
        fillDeliveryAddress(deliveryCountry);
        chooseShippingMethod(carrierName);
    }

    /**
     * Checkout of a logged-in customer: the personal information step is already done,
     * so we add a new delivery address and choose the shipping method.
     */
    @When("the shopper checks out, delivering to {string} by {string}")
    public void theShopperChecksOut(String deliveryCountry, String carrierName) {
        driver.get(CHECKOUT_URL);
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("checkout-addresses-step")));

        // A customer with saved addresses sees a list first; we always add a new address in the wanted country
        if (driver.findElements(By.name("address1")).isEmpty()) {
            wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("p.add-address a"))).click();
        }
        fillDeliveryAddress(deliveryCountry);
        chooseShippingMethod(carrierName);
    }

    // =====================================================================
    // Then
    // =====================================================================

    /** The order summary lists the coupon, and the total matches the independently calculated total. */
    @Then("the order summary shows the coupon discount and the expected total")
    public void theOrderSummaryShowsTheCouponAndTheExpectedTotal() {
        assertTrue(appliedVoucherNames().contains(COUPON_DISPLAY_NAME),
                "Expected the coupon '" + COUPON_DISPLAY_NAME + "' in the order summary");
        assertDisplayedTotalEqualsExpectedTotal();
    }

    /** The order summary lists no coupon, and the total matches the independently calculated total. */
    @Then("the order summary shows no coupon discount and the expected total")
    public void theOrderSummaryShowsNoCouponAndTheExpectedTotal() {
        assertFalse(appliedVoucherNames().contains(COUPON_DISPLAY_NAME),
                "Did not expect the coupon '" + COUPON_DISPLAY_NAME + "' in the order summary");
        assertDisplayedTotalEqualsExpectedTotal();
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    /**
     * Compares the "Total (tax incl.)" shown at the payment step with the total
     * that ExpectedPriceCalculator calculates from the configured pricing rules.
     */
    private void assertDisplayedTotalEqualsExpectedTotal() {
        BigDecimal expectedTotal = ExpectedPriceCalculator.expectedTotal(
                customerType, product, size, quantity, country, carrier, couponApplied);

        String totalText = driver.findElement(By.cssSelector("#js-checkout-summary .cart-total .value")).getText();
        BigDecimal displayedTotal = new BigDecimal(totalText.replaceAll("[^0-9.]", ""));

        assertEquals(0, expectedTotal.compareTo(displayedTotal),
                "Expected total " + expectedTotal + " but the shop shows " + displayedTotal);
    }

    /** Fills in the guest's personal information and accepts the required terms. */
    private void fillGuestPersonalInformation() {
        WebElement customerForm = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("customer-form")));
        customerForm.findElement(By.name("firstname")).sendKeys(GUEST_FIRST_NAME);
        customerForm.findElement(By.name("lastname")).sendKeys(GUEST_LAST_NAME);
        // A new email every run, so the guest is never mixed up with an existing account
        customerForm.findElement(By.name("email")).sendKeys("guest" + System.currentTimeMillis() + GUEST_EMAIL_DOMAIN);
        for (WebElement requiredCheckbox : customerForm.findElements(By.cssSelector("input[type='checkbox'][required]"))) {
            if (!requiredCheckbox.isSelected()) {
                clickWithJavaScript(requiredCheckbox);
            }
        }
        customerForm.findElement(By.cssSelector("button[name='continue']")).click();
    }

    /** Selects the shipping method by its name and continues to the payment step. */
    private void chooseShippingMethod(String carrierName) {
        carrier = carrierName;
        By deliveryOptions = By.cssSelector(".delivery-option");
        wait.until(ExpectedConditions.visibilityOfElementLocated(deliveryOptions));

        WebElement chosenOption = driver.findElements(deliveryOptions).stream()
                .filter(option -> option.findElement(By.cssSelector(".carrier-name")).getText().trim().equals(carrierName))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Shipping method not offered: " + carrierName));
        clickWithJavaScript(chosenOption.findElement(By.cssSelector("input[type='radio']")));

        wait.until(ExpectedConditions.elementToBeClickable(By.name("confirmDeliveryOption"))).click();
        wait.until(ExpectedConditions.attributeContains(By.id("checkout-payment-step"), "class", "-current"));
    }

    /** Chooses the country first (this reloads the address form), then fills the street, city and postcode. */
    private void fillDeliveryAddress(String deliveryCountry) {
        country = deliveryCountry;
        By countrySelect = By.name("id_country");
        WebElement countryField = wait.until(ExpectedConditions.visibilityOfElementLocated(countrySelect));
        String currentCountry = new Select(countryField).getFirstSelectedOption().getText().trim();
        if (!currentCountry.equals(deliveryCountry)) {
            new Select(countryField).selectByVisibleText(deliveryCountry);
            // Changing the country replaces the whole address form, so we wait until the old form is gone
            wait.until(ExpectedConditions.stalenessOf(countryField));
            wait.until(ExpectedConditions.visibilityOfElementLocated(countrySelect));
        }

        typeInto(By.name("address1"), STREET_BY_COUNTRY.get(deliveryCountry));
        typeInto(By.name("city"), CITY_BY_COUNTRY.get(deliveryCountry));
        typeInto(By.name("postcode"), POSTCODE_BY_COUNTRY.get(deliveryCountry));

        By continueButton = By.name("confirm-addresses");
        if (!driver.findElements(continueButton).isEmpty()) {
            // The form has the checkout "Continue" button: it saves the address and moves to shipping
            clickWhenReady(continueButton);
        } else {
            // After the form was re-drawn it only has a "Save" button: it saves the address and
            // returns to the list of addresses, where the new address is selected and we press "Continue"
            WebElement saveButton = wait.until(ExpectedConditions.elementToBeClickable(
                    By.cssSelector(".js-address-form button[type='submit']")));
            saveButton.click();
            wait.until(ExpectedConditions.stalenessOf(saveButton));
            clickWhenReady(continueButton);
        }
        wait.until(ExpectedConditions.attributeContains(By.id("checkout-delivery-step"), "class", "-current"));
    }

    /** Removes every product and voucher left in the cart of a logged-in customer. */
    private void emptyCart() {
        driver.get(CART_URL);
        By removeLinks = By.cssSelector("a.remove-from-cart, a[data-link-action='remove-voucher']");
        List<WebElement> links = driver.findElements(removeLinks);
        while (!links.isEmpty()) {
            WebElement link = links.get(0);
            link.click();
            wait.until(ExpectedConditions.stalenessOf(link));
            links = driver.findElements(removeLinks);
        }
    }

    /** Names of the vouchers listed in the checkout order summary. */
    private String appliedVoucherNames() {
        return driver.findElements(By.cssSelector("#js-checkout-summary .block-promo")).stream()
                .map(WebElement::getText)
                .reduce("", String::concat);
    }

    /**
     * Replaces the text of a form field. If the page re-draws the form while we type,
     * the field is looked up again and the typing is retried.
     */
    private void typeInto(By field, String text) {
        wait.until(d -> {
            WebElement input = d.findElement(field);
            input.sendKeys(Keys.chord(Keys.CONTROL, "a"), text);
            return text.equals(input.getDomProperty("value"));
        });
    }

    /**
     * Clicks an element as soon as it is visible and enabled. If the page re-draws the element
     * just before the click, the element is looked up again and the click is retried.
     */
    private void clickWhenReady(By target) {
        wait.until(d -> {
            WebElement element = d.findElement(target);
            if (!element.isDisplayed() || !element.isEnabled()) {
                return false;
            }
            element.click();
            return true;
        });
    }

    /** Some PrestaShop radio buttons and checkboxes are hidden behind styled labels, so a normal click fails. */
    private void clickWithJavaScript(WebElement element) {
        ((JavascriptExecutor) driver).executeScript("arguments[0].click();", element);
    }
}
