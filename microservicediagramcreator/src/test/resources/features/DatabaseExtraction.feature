Feature: Extract databases from service configuration
  Scenario: Extract referenced databases alongside the default Sybase database
    Given the service scan contains file "app/chart.yaml" with content:
      """
      name: app
      type: application
      """
    And the service scan contains file "app/values.yaml" with content:
      """
      enableDefaultConfiguration:
        - enableSybaseConfig
      volumes:
        - configMap:
            name: app-config
      """
    And the service scan contains file "app/values-prd.yaml" with content:
      """
      configMaps:
        - name: app-config
          data:
            postgres.yaml: |
              spring:
                datasource:
                  url: jdbc:postgresql://db:5432/orders
                  driver-class-name: org.postgresql.Driver
            duplicate.yaml: |
              spring:
                datasource:
                  url: jdbc:postgresql://other:5432/orders
                  driver-class-name: org.postgresql.Driver
            sybase.yaml: |
              spring:
                datasource:
                  url: jdbc:sybase:Tds:db:5000/invoices
                  driver-class-name: com.sybase.jdbc4.jdbc.SybDriver
        - name: unreferenced
          data:
            invalid.yaml: |
              spring:
                datasource:
                  driver-class-name: unsupported.Driver
      """
    When services are extracted from the scan directory
    Then the databases for extracted service "app" should be:
      | orders   | POSTGRESQL |
      | invoices | SYBASE     |
      | sybase   | SYBASE     |

  Scenario Outline: Reject incomplete or unsupported datasource configuration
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
    And the service scan contains file "app/values-prd.yaml" with content:
      """
      configMaps:
        - name: app-config
          data:
            app.yaml: |
              spring:
                datasource: <datasource>
      """
    Then extracting services should fail with an error containing "<error>"

    Examples:
      | datasource                                                                           | error                                    |
      | {driver-class-name: org.postgresql.Driver}                                           | Datasource URL                           |
      | {url: 'jdbc:postgresql://db:5432/'}                                                  | Datasource URL                           |
      | {url: 'jdbc:postgresql://db:5432/orders'}                                            | driver-class-name must be specified      |
      | {url: 'jdbc:postgresql://db:5432/orders', driver-class-name: unknown.Driver}          | Unsupported datasource driver-class-name |
