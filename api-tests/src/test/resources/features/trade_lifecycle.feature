@trade
Feature: Trade lifecycle and valuation
  As a treasury back-office user
  I want trades to move through a controlled lifecycle with a full audit trail
  So that every status change is traceable to a person

  Background:
    Given the treasury trade system is reachable

  @smoke
  Scenario: A trade moves through the full lifecycle and every step is audited
    Given a T_BILL trade for 1000000.00 at 2.75 percent settling today and maturing in 90 days
    When alice creates the trade
    Then the response status is 201
    And the response field "status" is "NEW"
    When bob moves the trade to VALIDATED
    And carol moves the trade to CONFIRMED
    And bob moves the trade to SETTLED
    Then the response status is 200
    And the response field "status" is "SETTLED"
    And the audit trail shows statuses "NEW,VALIDATED,CONFIRMED,SETTLED"
    And the audit trail shows users "alice,bob,carol,bob"

  Scenario: Creating a trade returns its location and starts at version 0
    Given a REPO trade for 5000000.00 at 2.50 percent settling tomorrow and maturing in 30 days
    When alice creates the trade
    Then the response status is 201
    And the Location header ends with the trade reference
    And the response field "status" is "NEW"
    And the response field "version" is "0"

  # Expected values were verified by hand with simplified ACT/365 simple interest:
  #   T-Bill 2.75% / 90d:  1,000,000 / (1 + 0.0275*90/365)  = 993,264.85
  #   T-Bill 3.65% / 100d: 1,000,000 / 1.01                  = 990,099.01
  #   Repo   3.65% / 10d:  1,000,000 * 0.0365 * 10 / 365     = 1,000.00
  Scenario Outline: Valuation follows the ACT/365 convention
    Given a <type> trade for <notional> at <rate> percent settling today and maturing in <days> days
    And the trade was created by alice
    When I request the valuation of the trade
    Then the response status is 200
    And the response field "days" equals the number <days>
    And the response field "settlementAmount" equals the number <settlementAmount>
    And the response field "maturityAmount" equals the number <maturityAmount>
    And the response field "interest" equals the number <interest>

    Examples:
      | type   | notional   | rate | days | settlementAmount | maturityAmount | interest |
      | T_BILL | 1000000.00 | 2.75 | 90   | 993264.85        | 1000000.00     | 6735.15  |
      | T_BILL | 1000000.00 | 3.65 | 100  | 990099.01        | 1000000.00     | 9900.99  |
      | REPO   | 1000000.00 | 3.65 | 10   | 1000000.00       | 1001000.00     | 1000.00  |

  Scenario: Listing trades by status includes a newly created trade
    Given a T_BILL trade for 250000.00 at 2.10 percent settling today and maturing in 60 days
    And the trade was created by alice
    When I list trades with status NEW
    Then the response status is 200
    And the trade list contains the trade
