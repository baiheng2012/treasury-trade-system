@valet
Feature: Bank of Canada Valet API - daily exchange rates
  As a treasury analyst
  I want to retrieve official CAD exchange rates from the Valet API
  So that I can rely on them as market data inputs

  Background:
    Given the Bank of Canada Valet API is reachable

  @smoke
  Scenario: Latest USD/CAD observations are returned with valid values
    When I request the 3 most recent observations of FXUSDCAD
    Then the response status is 200
    And the response contains 3 observations
    And every observation has a positive numeric value
    And the observations are sorted descending by date
    

  @contract
  Scenario: The response structure follows the published contract
    When I request the 5 most recent observations of FXUSDCAD
    Then the response status is 200
    And the response matches the observations JSON schema
    And the series FXUSDCAD is labelled "USD/CAD"

  @contract
  Scenario Outline: Major CAD exchange rate series are available
    When I request the 2 most recent observations of <series>
    Then the response status is 200
    And the response contains 2 observations
    And every observation has a positive numeric value

    Examples:
      | series   |
      | FXUSDCAD |
      | FXEURCAD |
      | FXGBPCAD |
      | FXJPYCAD |

  Scenario: Date range filtering only returns dates inside the range
    When I request observations of FXUSDCAD from "2024-01-02" to "2024-01-12"
    Then the response status is 200
    And every observation date is between "2024-01-02" and "2024-01-12"
    And the observations are sorted ascending by date

  @negative
  Scenario: An unknown series is rejected
    When I request the 1 most recent observations of the series NOT_A_REAL_SERIES
    Then the response status is 404

  @performance
  Scenario: Responses arrive in acceptable time
    When I request the 10 most recent observations of FXUSDCAD
    Then the response status is 200
    And the response time is under 3000 milliseconds
