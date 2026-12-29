# E-commerce Checkout Test Automation

Automated end-to-end tests for the checkout of [PrestaShop](https://www.prestashop.com), an open-source online store. The tests buy products as a guest, a registered customer and a VIP customer, and check that the final price is correct for different mixes of discounts, taxes and shipping. Built as a pair project for a software quality engineering course at Ben-Gurion University.

![A test applying a coupon and completing the checkout steps](demo.gif)

*One of the tests running: a registered customer with a coupon goes through the checkout.*

## What it does

- **Chooses the tests:** 7 parameters give 240 valid combinations. Combinatorial Test Design with the ACTS tool reduces them to 10 tests that still cover every valid pair of values.
- **Describes them in plain language:** the 10 tests are written as Cucumber scenarios, in 4 groups by checkout flow.
- **Runs them in a real browser:** Selenium drives Chrome through the store, from the product search to the payment step.
- **Checks the price independently:** a separate calculator computes the expected total from the pricing rules, and never reads a price from the page.
- **Starts clean every time:** the store's database is restored from a backup before each test, so the tests do not affect each other.

## The test model

| Parameter | Values |
|---|---|
| Customer | Guest, Registered, VIP (15% group discount) |
| Size | Base price, or +€20 |
| Product discount | Yes (5%), No |
| Coupon | Yes (20%), No |
| Shipping | Standard, Express, Pickup |
| Country | United Kingdom (7% tax), Israel (14% tax) |
| Quantity | 2, or 3 (a 10% quantity discount starts at 3) |

One constraint: pickup is only available in the United Kingdom.

The model and the generated tests are in [`Deliverables/CTD`](Deliverables/CTD).

## Example scenario

```gherkin
Scenario Outline: Group B - a guest checks out with a coupon (test <testId>)
  Given the shopper is a guest customer
  When the shopper adds <quantity> units of "<product>" in size "<size>" to the cart
  And the shopper applies the coupon code "SAVE20"
  And the shopper checks out as a guest, delivering to "<country>" by "<carrier>"
  Then the order summary shows the coupon discount and the expected total
```

## Pricing rules found by manual testing

The expected prices are based on how the store behaves:

- The product discount and the quantity discount do not add up. From 3 units, only the 10% applies.
- The VIP discount is part of the product price, and is applied together with the other discounts.
- The coupon applies to the products including tax, and not to shipping.
- Prices are rounded half up, once per cart line.

## Running the tests

Requires Docker, Java 17, Maven and Chrome.

**1. Start the store**

```bash
cd SUT/prestashop
docker compose up -d
```

Wait a few minutes, until the store opens at http://localhost:8080.

**2. Run the tests**

```bash
cd ../../Cucumber
mvn test
```

The accounts and passwords in this repository belong to a local demo store, and are not used anywhere else.

## Project structure

| Path | Contents |
|---|---|
| `Cucumber/src/test/resources` | The scenarios |
| `Cucumber/src/test/java` | The Selenium steps and the price calculator |
| `Deliverables/CTD` | The test model and the generated tests |
| `Deliverables/prestashop_db_backup.sql.gz` | The prepared store data |
| `SUT/prestashop` | Docker setup of the store |

The project skeleton and the Docker setup were provided by the course under the MIT license.

## Result

All 10 tests pass, and no pricing bugs were found.
