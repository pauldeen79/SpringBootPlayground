Feature: Infer Kafka topics from Java sources
  Scenario: Extract and merge event types through chart parsing
    Given the service scan contains file "helm/chart.yaml" with content:
      """
      name: orders
      type: application
      """
    And the service scan contains file "src/main/java/example/OrderEventProducer.java" with content:
      """
      class OrderEventProducer {
          // KafkaTemplate<String, CommentedEvent> ignored;
          KafkaTemplate<
              java.util.Map<String, String>,
              example.OrderEvent
          > template;
          KafkaTemplate<String, OrderEvent> duplicate;
      }
      """
    And the service scan contains file "src/main/java/example/OtherEventProducter.java" with content:
      """
      class OtherEventProducter {
          KafkaTemplate<String, PaymentEvent> template;
          KafkaTemplate<String, PublishedEvent> published;
      }
      """
    And the service scan contains file "src/main/java/example/OrderEventListener.java" with content:
      """
      class OrderEventListener {
          @org.springframework.kafka.annotation.KafkaListener(
              topics = {example.OrderEvent.ORDER_TOPIC, PaymentEvent.PAYMENT_TOPIC,
                        ShipmentEvent.SHIPMENT_TOPIC},
              groupId = "group"
          )
          void listen() {}
          @KafkaListener(topics = ReceivedEvent.RECEIVED_TOPIC)
          void receive() {}
          // @KafkaListener(topics = CommentedEvent.TOPIC)
      }
      """
    And the service scan contains file "src/main/java/example/NotAProducer.java" with content:
      """
      class NotAProducer { KafkaTemplate<String, IgnoredEvent> template; }
      """
    When services are extracted from the scan directory
    Then the Kafka topics for extracted service "orders" should be:
      | OrderEvent    | true  | true  |
      | PaymentEvent  | true  | true  |
      | PublishedEvent | false | true  |
      | ReceivedEvent | true  | false |
      | ShipmentEvent | true  | false |

  Scenario: An empty repository has no topics
    When Kafka topics are scanned
    Then no Kafka topics should be found

  Scenario: Unsupported expressions do not create topics
    Given the service scan contains file "src/ExampleEventProducer.java" with content:
      """
      class ExampleEventProducer {
          KafkaTemplate<String, Envelope<OrderEvent>> template;
          KafkaTemplate raw;
      }
      """
    And the service scan contains file "src/ExampleEventListener.java" with content:
      """
      class ExampleEventListener {
          @KafkaListener(topics = {"${topic.name}", OrderEvent.ORDER_TOPIC})
          void listen() {}
          @KafkaListener(topicPattern = "events.*")
          void pattern() {}
      }
      """
    When Kafka topics are scanned
    Then the scanned Kafka topics should be:
      | OrderEvent | true | false |

  Scenario: Invalid Java source reports its path
    Given the service scan contains file "src/BrokenEventProducer.java" with content:
      """
      class BrokenEventProducer {
      """
    Then scanning Kafka topics should fail with the source path "src/BrokenEventProducer.java"

  Scenario: A missing repository is reported
    Then scanning Kafka topics from a missing repository should fail
