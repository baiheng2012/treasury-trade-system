@trade
Feature: Concurrency and load
  The system must stay correct and responsive when several users act at the same time.

  Background:
    Given the treasury trade system is reachable

  @concurrency
  Scenario: Only one of several simultaneous validations wins
    Given a T_BILL trade for 1000000.00 at 2.75 percent settling today and maturing in 90 days
    And the trade was created by alice
    When 8 users try to move the trade to VALIDATED at the same moment
    Then exactly 1 request succeeded
    And all other requests were rejected with status 409
    And the stored trade has status VALIDATED
    And the stored trade has version 1
    And the audit trail shows statuses "NEW,VALIDATED"

  @concurrency
  Scenario: Only one of several simultaneous creations of the same reference wins
    Given a T_BILL trade for 1000000.00 at 2.75 percent settling today and maturing in 90 days
    When 8 users try to create the trade at the same moment
    Then exactly 1 request succeeded
    And all other requests were rejected with status 409
    And the stored trade has status NEW
    And the audit trail shows statuses "NEW"

  # Thresholds are a first guess for a local dev machine; adjust after seeing real numbers.
  @performance
  Scenario: Create-and-read cycles stay fast under parallel load
    When I run 200 create-and-read cycles with 10 parallel users
    Then all load requests succeeded
    And the 95th percentile response time is under 1000 milliseconds
