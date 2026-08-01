@trade @negative
Feature: Trade system error handling
  The API must reject invalid requests with the right status code and a useful message,
  and a rejected request must never change stored data.

  Background:
    Given the treasury trade system is reachable

  Scenario: A trade cannot skip lifecycle states
    Given a T_BILL trade for 1000000.00 at 2.75 percent settling today and maturing in 90 days
    And the trade was created by alice
    When bob moves the trade to SETTLED
    Then the response status is 409
    And the error message contains "Cannot transition"
    And the stored trade has status NEW
    And the audit trail shows statuses "NEW"

  Scenario: A settled trade cannot be cancelled
    Given a T_BILL trade for 1000000.00 at 2.75 percent settling today and maturing in 90 days
    And the trade was created by alice
    And the trade was moved to VALIDATED by bob
    And the trade was moved to CONFIRMED by bob
    And the trade was moved to SETTLED by bob
    When bob moves the trade to CANCELLED
    Then the response status is 409
    And the stored trade has status SETTLED

  Scenario: A trade cannot settle before its settlement date
    Given a REPO trade for 5000000.00 at 2.50 percent settling tomorrow and maturing in 30 days
    And the trade was created by alice
    And the trade was moved to VALIDATED by bob
    And the trade was moved to CONFIRMED by bob
    When bob moves the trade to SETTLED
    Then the response status is 422
    And the error message contains "settlement date"
    And the stored trade has status CONFIRMED

  Scenario: Creating a trade with an existing reference is rejected
    Given a T_BILL trade for 1000000.00 at 2.75 percent settling today and maturing in 90 days
    And the trade was created by alice
    When alice creates the trade
    Then the response status is 409
    And the error message contains "already exists"

  Scenario: Looking up an unknown trade returns 404
    When I look up the trade "DOES-NOT-EXIST"
    Then the response status is 404
    And the error message contains "Trade not found"

  Scenario: The acting user header is mandatory
    Given a T_BILL trade for 1000000.00 at 2.75 percent settling today and maturing in 90 days
    When the trade is created without a user header
    Then the response status is 400
    And the error message contains "X-User"

  Scenario: Maturity on the settlement date violates a business rule
    Given a T_BILL trade for 1000000.00 at 2.75 percent settling today and maturing in 0 days
    When alice creates the trade
    Then the response status is 422
    And the error message contains "maturity"

  Scenario Outline: Invalid field values are rejected with field-level details
    Given a T_BILL trade for 1000000.00 at 2.75 percent settling today and maturing in 90 days
    And the draft <field> is "<value>"
    When alice creates the trade
    Then the response status is 400
    And the error details mention "<field>"

    Examples:
      | field    | value    |
      | currency | cad      |
      | currency | CADD     |
      | notional | -5       |
      | notional | 0        |
      | tradeRef | bad ref! |
