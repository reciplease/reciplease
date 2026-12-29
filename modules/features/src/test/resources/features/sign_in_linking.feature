Feature: Linking another way to sign in

  Scenario: A linked single sign-on account signs in to the same user and house
    Given "cook" signed in with "google"
    And a house "Test House" owned by that user
    When that user links their "oidc" account "oidc-subject-1"
    And someone signs in with the "oidc" account "oidc-subject-1"
    Then they are the same user as "cook"
    And "cook" can list the pantry in "Test House"
