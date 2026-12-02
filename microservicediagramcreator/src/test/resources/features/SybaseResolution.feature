Feature: Determine Sybase Database Usage from Values Configuration
  As a deployment analysis system
  I want to check if enableSybaseConfig is listed under enableDefaultConfiguration in values.yaml
  So that I can identify whether the service uses one or more Kafka topics

  Scenario: Service uses a Sybase database when enableSybaseConfig is enabled
    Given a "values.yaml" file exists with the following content:
      """
      ---
      enableDefaultConfiguration:
        - enableKafkaConfig
        - enableSybaseConfig
      """
    When the values configuration is parsed
    Then the service should use a Sybase database

  Scenario: Service does not use a Sybase database when enableSybaseConfig is omitted
    Given a "values.yaml" file exists with the following content:
      """
      ---
      enableDefaultConfiguration:
        - enableKafkaConfig
      """
    When the values configuration is parsed
    Then the service should not use a Sybase database
