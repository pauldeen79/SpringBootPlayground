# Microservice diagram creator

Kafka topic labels are inferred from Java source, without compiling the scanned
repository. For each chart, the scanner recursively searches the chart
directory's parent, which must be the root of that service's repository. If
multiple services share that parent, their sources will be attributed to each
chart.

The scanner reads `*EventProducer.java` (also `*EventProducter.java`) and
`*EventListener.java`. It uses the second `KafkaTemplate` type argument for
publishers and the class in `@KafkaListener(topics = SomeEvent.SOME_EVENT_TOPIC)`
for subscribers. Arrays of listener topic constants are supported. These labels
are event class names, not the actual Kafka topic string values; the convention
must map each event class to its topic. Unsupported expressions and generic
value types are reported in the logs and cannot be resolved.
