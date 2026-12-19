# Creates ScaleFlow Stage 7 Kafka topics (single-node dev: replication-factor=1, partitions=3).
# Idempotent via --if-not-exists; never deletes topics (delete.topic.enable=false on Windows).

$ErrorActionPreference = "Stop"
$env:JAVA_HOME = "D:\Java\jdk-21"
$env:LOG_DIR = "D:\Kafka\logs"
$bootstrap = if ($env:KAFKA_BOOTSTRAP_SERVERS) { $env:KAFKA_BOOTSTRAP_SERVERS } else { "localhost:9092" }

$primaryTopics = @(
    "inventory.events",
    "order.events",
    "payment.events",
    "supplier.events",
    "shipment.events",
    "notification.events"
)

foreach ($topic in $primaryTopics) {
    foreach ($name in @($topic, "$topic.retry", "$topic.dlt")) {
        Write-Host "Ensuring topic: $name"
        & "D:\Kafka\bin\windows\kafka-topics.bat" `
            --bootstrap-server $bootstrap `
            --create --if-not-exists `
            --topic $name `
            --partitions 3 `
            --replication-factor 1
    }
}

Write-Host "`nCurrent topics:"
& "D:\Kafka\bin\windows\kafka-topics.bat" --bootstrap-server $bootstrap --list
