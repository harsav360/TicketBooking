# TicketBlitz Microservices Platform

A high-performance ticket booking system built with Spring Boot microservices architecture, designed to handle high-concurrency scenarios using Kafka, Redis, and PostgreSQL.

## Architecture Overview

```
┌─────────────┐
│  API Gateway │ (Port 8080) - Rate Limiting with Redis
└──────┬──────┘
       │
       ├──────► Booking Service (Port 8081) - Kafka Producer
       │
       └──────► Inventory Service (Port 8082) - Kafka Consumer
                └─► PostgreSQL (Tickets DB)
                └─► Redis (Distributed Locking)
```

## Services

### 1. API Gateway
- **Port**: 8080
- **Purpose**: Entry point with rate limiting
- **Tech**: Spring Cloud Gateway, Redis
- **Features**: IP-based rate limiting (10 req/sec, burst 20)

### 2. Booking Service
- **Port**: 8081
- **Purpose**: High-traffic request handler (async)
- **Tech**: Spring Boot, Kafka Producer
- **Flow**: Receives booking requests → Publishes to Kafka → Returns immediately

### 3. Inventory Service
- **Port**: 8082
- **Purpose**: Processes bookings with concurrency control
- **Tech**: Spring Boot, Kafka Consumer, PostgreSQL, Redis
- **Features**: 
  - Redis atomic operations for fast inventory checks
  - PostgreSQL with optimistic locking
  - Dual-layer concurrency control

## Infrastructure

- **PostgreSQL** (Port 5432): Persistent storage for tickets and bookings
- **Redis** (Port 6379): Distributed locking and caching
- **Kafka** (Port 9092): Event streaming (KRaft mode, no Zookeeper)

## Prerequisites

- **Docker Desktop** installed and running
- **Docker Compose** v3.8+
- At least **4GB RAM** available for Docker
- **Ports available**: 5432, 6379, 8080, 8081, 8082, 9092

## Quick Start

### Option 1: Using Docker Compose (Recommended)

```powershell
# Start all services (infrastructure + microservices)
docker-compose up --build

# Or run in detached mode
docker-compose up --build -d

# View logs
docker-compose logs -f

# Stop all services
docker-compose down

# Stop and remove volumes (clean slate)
docker-compose down -v
```

### Option 2: Infrastructure Only (for local development)

```powershell
# Start only PostgreSQL, Redis, and Kafka
docker-compose up postgres redis kafka

# Then run microservices locally with Maven
cd api-gateway
mvn spring-boot:run

cd booking-service
mvn spring-boot:run

cd inventory-service
mvn spring-boot:run
```

## Testing the System

### 1. Check Service Health

```powershell
# API Gateway
curl http://localhost:8080/actuator/health

# Booking Service (direct)
curl http://localhost:8081/actuator/health

# Inventory Service (direct)
curl http://localhost:8082/actuator/health
```

### 2. Create a Booking

```powershell
# Via API Gateway (with rate limiting)
Invoke-RestMethod -Uri "http://localhost:8080/api/bookings" `
  -Method POST `
  -ContentType "application/json" `
  -Body '{"userId":"user123","eventId":101,"sectionId":1,"quantity":2}'

# Direct to Booking Service (bypass gateway)
Invoke-RestMethod -Uri "http://localhost:8081/api/bookings" `
  -Method POST `
  -ContentType "application/json" `
  -Body '{"userId":"user456","eventId":101,"sectionId":1,"quantity":1}'
```

### 3. Test Rate Limiting

```powershell
# Send 25 rapid requests (should see rate limiting after 20)
1..25 | ForEach-Object {
    Invoke-RestMethod -Uri "http://localhost:8080/api/bookings" `
      -Method POST `
      -ContentType "application/json" `
      -Body "{`"userId`":`"user$_`",`"eventId`":101,`"sectionId`":1,`"quantity`":1}"
    Write-Host "Request $_"
}
```

### 4. Monitor Kafka Messages

```powershell
# Enter Kafka container
docker exec -it tb-kafka bash

# List topics
kafka-topics.sh --bootstrap-server localhost:9092 --list

# Consume messages from booking topic
kafka-console-consumer.sh --bootstrap-server localhost:9092 \
  --topic ticket-booking-topic --from-beginning
```

### 5. Check Database

```powershell
# Connect to PostgreSQL
docker exec -it tb-postgres psql -U admin -d ticketblitz_db

# View sections
SELECT * FROM sections;

# View bookings
SELECT * FROM bookings;

# Check available seats
SELECT id, name, available_seats, total_capacity FROM sections WHERE id = 1;
```

### 6. Check Redis Cache

```powershell
# Enter Redis container
docker exec -it tb-redis redis-cli

# Check inventory count
GET ticket_section_1

# View all keys
KEYS *
```

## Sample Test Data

The system automatically seeds data on startup:
- **Section ID**: 1
- **Event ID**: 101
- **Name**: VIP Front Row
- **Total Capacity**: 100 seats
- **Price**: $150.00

## Configuration

### Environment Variables (docker-compose.yml)

All services are configured via environment variables in `docker-compose.yml`. You can override any Spring Boot property:

```yaml
environment:
  SPRING_DATASOURCE_URL: jdbc:postgresql://postgres:5432/ticketblitz_db
  SPRING_KAFKA_BOOTSTRAP_SERVERS: kafka:9092
  SPRING_DATA_REDIS_HOST: redis
```

### Application Properties

Each service has its own `application.yaml`:
- `api-gateway/src/main/resources/application.yaml`
- `booking-service/src/main/resources/application.yaml`
- `inventory-service/src/main/resources/application.yaml`

## Troubleshooting

### Services won't start

```powershell
# Check logs
docker-compose logs [service-name]

# Rebuild from scratch
docker-compose down -v
docker-compose build --no-cache
docker-compose up
```

### Connection refused errors

- Ensure all infrastructure services (postgres, redis, kafka) are fully started
- Wait 30-60 seconds for Kafka to initialize
- Check with: `docker-compose ps`

### Port already in use

```powershell
# Find what's using the port (example: 8080)
netstat -ano | findstr :8080

# Kill the process (replace PID)
taskkill /PID <PID> /F
```

### Database issues

```powershell
# Reset database
docker-compose down -v
docker-compose up postgres -d
# Wait 10 seconds, then start other services
docker-compose up
```

### Maven build fails

```powershell
# Clean and rebuild
cd [service-directory]
mvn clean install -DskipTests
```

## Performance Considerations

1. **Concurrency Handling**:
   - Redis provides O(1) atomic operations for 10K+ requests/sec
   - PostgreSQL optimistic locking prevents overselling
   - Kafka decouples services for async processing

2. **Rate Limiting**:
   - API Gateway limits: 10 req/sec, burst capacity 20
   - Adjust in `api-gateway/src/main/resources/application.yaml`

3. **Scalability**:
   - Kafka topic has 3 partitions (can scale to 3 consumers)
   - Add replicas in docker-compose: `deploy.replicas: 3`

## Project Structure

```
TicketBlitz_Microservices/
├── api-gateway/           # Spring Cloud Gateway with rate limiting
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── booking-service/       # Kafka producer (async requests)
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
├── inventory-service/     # Kafka consumer (processes bookings)
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/
└── docker-compose.yml     # Orchestrates all services
```

## Technology Stack

- **Java 21**
- **Spring Boot 4.0.0**
- **Spring Cloud Gateway 2025.1.0**
- **PostgreSQL 16**
- **Redis 7 (Alpine)**
- **Apache Kafka 3.x (Bitnami)**
- **Docker & Docker Compose**
- **Maven 3.9**

## Development Tips

### Hot Reload (Local Development)

Use Spring DevTools for faster development:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-devtools</artifactId>
    <scope>runtime</scope>
    <optional>true</optional>
</dependency>
```

### View Application Logs

```powershell
# All services
docker-compose logs -f

# Specific service
docker-compose logs -f inventory-service

# Last 100 lines
docker-compose logs --tail=100 booking-service
```

### Restart Single Service

```powershell
docker-compose restart booking-service
```

## Production Recommendations

1. **Security**:
   - Change default passwords in docker-compose.yml
   - Add authentication/authorization (JWT, OAuth2)
   - Use secrets management (Docker secrets, HashiCorp Vault)

2. **Monitoring**:
   - Add Prometheus + Grafana
   - Use Spring Boot Actuator metrics
   - Implement distributed tracing (Zipkin, Jaeger)

3. **Resilience**:
   - Add circuit breakers (Resilience4j)
   - Implement retry logic
   - Configure Kafka consumer error handling

4. **Database**:
   - Use connection pooling (HikariCP is included)
   - Set up database backups
   - Consider read replicas for scaling

## License

This is a demonstration project for learning microservices architecture.

## Support

For issues or questions:
1. Check logs: `docker-compose logs -f`
2. Verify services: `docker-compose ps`
3. Review this README
4. Check application.yaml configurations

