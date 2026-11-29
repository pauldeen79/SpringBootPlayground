Feature: Extract services from Helm chart directories
  Scenario: Extract direct application charts and referenced REST clients
    Given the service scan contains file "first/chart.yaml" with content:
      """
      name: first-service
      type: application
      """
    And the service scan contains file "first/values.yaml" with content:
      """
      volumes:
        - configMap:
            name: app-config
        - secret:
            secretName: ignored
      """
    And the service scan contains file "first/values-prd.yaml" with content:
      """
      configMaps:
        - name: app-config
          data:
            app.yaml: |
              com.mycompany:
                web.rest-clients:
                  second-service:
                    base-url: http://second-service:8080
                  billing-service:
                    base-url: http://billing-service:8080
        - name: unrelated
          data:
            invalid.yaml: "spring: ["
      """
    And the service scan contains file "second/chart.yml" with content:
      """
      name: second-service
      type: application
      """
    And the service scan contains file "library/chart.yaml" with content:
      """
      name: shared-library
      type: library
      """
    And the service scan contains file "container/nested/chart.yaml" with content:
      """
      name: nested-service
      type: application
      """
    And the service scan contains file "not-a-directory" with content:
      """
      ignored
      """
    When services are extracted from the scan directory
    Then the extracted service names and aliases should be:
      | first-service  | first_service  |
      | second-service | second_service |
    And the REST client keys for extracted service "first-service" should be:
      | second-service  |
      | billing-service |

  Scenario: A missing scan directory is reported
    Then extracting services from a missing scan directory should fail

  Scenario: Invalid referenced ConfigMap data is reported
    Given the service scan contains file "app/chart.yaml" with content:
      """
      name: app
      type: application
      """
    And the service scan contains file "app/values.yaml" with content:
      """
      volumes:
        - configMap:
            name: app-config
      """
    And the service scan contains file "app/values-acc.yaml" with content:
      """
      configMaps:
        - name: app-config
          data:
            app.yaml: "spring: ["
      """
    Then extracting services with invalid referenced ConfigMap data should fail
