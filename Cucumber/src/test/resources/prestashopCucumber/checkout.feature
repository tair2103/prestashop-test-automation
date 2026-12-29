Feature: Correct final price at PrestaShop checkout
  As a shop customer
  I want the checkout to show the correct final price
  So that I pay exactly according to the product price, discounts, tax and shipping rules

  # Each scenario below is one group of tests from the CTD pairwise test suite.
  # Each row in "Examples" is one CTD test (see Deliverables/CTD/prestashop_tests.csv).
  # Value mapping from the CTD model:
  #   SpecificPrice: Yes -> "Test Product B", No -> "Test Product A"
  #   Product:       BaseCombination -> size "M" (both products)
  #                  PricedCombination -> size "L" (Test Product A) / size "S" (Test Product B), +20 price impact
  #   Quantity:      Low -> 2, High -> 3
  #   Country:       Domestic -> "United Kingdom", International -> "Israel"

  Background:
    Given the store contains the prepared test data

  Scenario Outline: Group A - a guest checks out without a coupon (test <testId>)
    Given the shopper is a guest customer
    When the shopper adds <quantity> units of "<product>" in size "<size>" to the cart
    And the shopper checks out as a guest, delivering to "<country>" by "<carrier>"
    Then the order summary shows no coupon discount and the expected total

    Examples:
      | testId | product        | size | quantity | country | carrier |
      | 5      | Test Product B | S    | 3        | Israel  | Express |

  Scenario Outline: Group B - a guest checks out with a coupon (test <testId>)
    Given the shopper is a guest customer
    When the shopper adds <quantity> units of "<product>" in size "<size>" to the cart
    And the shopper applies the coupon code "SAVE20"
    And the shopper checks out as a guest, delivering to "<country>" by "<carrier>"
    Then the order summary shows the coupon discount and the expected total

    Examples:
      | testId | product        | size | quantity | country        | carrier           |
      | 4      | Test Product A | M    | 2        | Israel         | Standard          |
      | 6      | Test Product A | M    | 3        | United Kingdom | Click and collect |

  Scenario Outline: Group C - a logged-in customer checks out without a coupon (test <testId>)
    Given the shopper is logged in as a "<customerType>" customer
    When the shopper adds <quantity> units of "<product>" in size "<size>" to the cart
    And the shopper checks out, delivering to "<country>" by "<carrier>"
    Then the order summary shows no coupon discount and the expected total

    Examples:
      | testId | customerType | product        | size | quantity | country        | carrier           |
      | 1      | VIP          | Test Product A | L    | 3        | Israel         | Standard          |
      | 3      | VIP          | Test Product B | S    | 3        | United Kingdom | Click and collect |
      | 8      | Registered   | Test Product A | M    | 2        | Israel         | Express           |
      | 10     | Registered   | Test Product B | S    | 2        | United Kingdom | Click and collect |

  Scenario Outline: Group D - a logged-in customer checks out with a coupon (test <testId>)
    Given the shopper is logged in as a "<customerType>" customer
    When the shopper adds <quantity> units of "<product>" in size "<size>" to the cart
    And the shopper applies the coupon code "SAVE20"
    And the shopper checks out, delivering to "<country>" by "<carrier>"
    Then the order summary shows the coupon discount and the expected total

    Examples:
      | testId | customerType | product        | size | quantity | country        | carrier           |
      | 2      | VIP          | Test Product B | M    | 2        | United Kingdom | Express           |
      | 7      | Registered   | Test Product B | S    | 2        | United Kingdom | Standard          |
      | 9      | Registered   | Test Product A | L    | 3        | United Kingdom | Click and collect |
