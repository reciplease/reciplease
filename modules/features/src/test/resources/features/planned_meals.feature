Feature: Scaling a recipe when planning a meal

  Background:
    Given a house "Test House" owned by "owner-1"

  Scenario: Planning more servings than the recipe makes derives a scale factor and leaves the recipe untouched
    Given a public recipe "Lasagna" that makes 4 servings
    When "owner-1" plans "Dinner" from recipe "Lasagna" for 6 servings
    Then the response status is 201
    And the planned meal has 6 servings and a scale factor of 1.5
    And recipe "Lasagna" still makes 4 servings
    When "owner-1" fetches the planned meal
    Then the response status is 200
    And the planned meal has 6 servings and a scale factor of 1.5

  Scenario: Planning a recipe with no servings by an explicit factor
    Given a public recipe "Soup"
    When "owner-1" plans "Lunch" from recipe "Soup" with a scale factor of 0.5
    Then the response status is 201
    And the planned meal has no servings and a scale factor of 0.5

  Scenario: Planning without any scaling keeps working
    Given a public recipe "Toast"
    When "owner-1" plans "Breakfast" from recipe "Toast" without scaling
    Then the response status is 201
    And the planned meal has no servings and a scale factor of 1.0

  Scenario: A non-positive scale factor is rejected
    Given a public recipe "Toast"
    When "owner-1" plans "Breakfast" from recipe "Toast" with a scale factor of -2
    Then the response status is 400
