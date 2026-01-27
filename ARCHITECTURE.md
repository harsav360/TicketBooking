# TicketBlitz Microservices - Architecture Diagrams

## High-Level System Architecture

```mermaid
flowchart TB
    subgraph Client Layer
        WEB[🌐 Web Client]
        MOBILE[📱 Mobile Client]
        API_CLIENT[🔌 API Client]
    end

    subgraph API Gateway Layer
        GATEWAY[🚪 API Gateway<br/>Port: 8080]
        RATE_LIMITER[⏱️ Rate Limiter<br/>10 req/sec, burst 20]
    end

    subgraph Microservices Layer
        BOOKING[📝 Booking Service<br/>Port: 8081]
        INVENTORY[📦 Inventory Service<br/>Port: 8082]
    end

    subgraph Message Broker
        KAFKA[📨 Apache Kafka<br/>Port: 9092<br/>KRaft Mode]
        TOPIC[📋 ticket-booking-topic<br/>3 Partitions]
    end

    subgraph Data Layer
        POSTGRES[(🐘 PostgreSQL<br/>Port: 5432<br/>ticketblitz_db)]
        REDIS[(🔴 Redis<br/>Port: 6379)]
    end

    WEB --> GATEWAY
    MOBILE --> GATEWAY
    API_CLIENT --> GATEWAY
    
    GATEWAY --> RATE_LIMITER
    RATE_LIMITER --> REDIS
    
    GATEWAY -->|/api/bookings/**| BOOKING
    GATEWAY -->|/api/inventory/**| INVENTORY
    
    BOOKING -->|Produce| KAFKA
    KAFKA --> TOPIC
    TOPIC -->|Consume| INVENTORY
    
    INVENTORY --> POSTGRES
    INVENTORY -->|Distributed Lock| REDIS
    
    style GATEWAY fill:#4CAF50,color:#fff
    style BOOKING fill:#2196F3,color:#fff
    style INVENTORY fill:#FF9800,color:#fff
    style KAFKA fill:#231F20,color:#fff
    style POSTGRES fill:#336791,color:#fff
    style REDIS fill:#DC382D,color:#fff
```

---

## Detailed Component Architecture

```mermaid
flowchart LR
    subgraph "API Gateway (Port 8080)"
        direction TB
        GW_APP[Application.java]
        GW_CONFIG[GatewayConfig.java]
        GW_RESOLVER[UserKeyResolver Bean]
        
        GW_APP --> GW_CONFIG
        GW_CONFIG --> GW_RESOLVER
    end

    subgraph "Booking Service (Port 8081)"
        direction TB
        BS_APP[BookingServiceApplication.java]
        BS_CTRL[BookingController]
        BS_SVC[BookingProducer]
        BS_DTO[BookingRequest DTO]
        BS_EX[Exception Handler]
        
        BS_APP --> BS_CTRL
        BS_CTRL --> BS_SVC
        BS_SVC --> BS_DTO
        BS_CTRL --> BS_EX
    end

    subgraph "Inventory Service (Port 8082)"
        direction TB
        IS_APP[InventoryServiceApplication.java]
        IS_CONSUMER[InventoryConsumer]
        IS_SVC[TicketService]
        IS_REPO_B[BookingRepository]
        IS_REPO_S[SectionRepository]
        IS_ENT_B[Booking Entity]
        IS_ENT_S[Section Entity]
        IS_UTIL[Utility Classes]
        
        IS_APP --> IS_CONSUMER
        IS_CONSUMER --> IS_SVC
        IS_SVC --> IS_REPO_B
        IS_SVC --> IS_REPO_S
        IS_REPO_B --> IS_ENT_B
        IS_REPO_S --> IS_ENT_S
    end

    GW_CONFIG -.->|Route| BS_CTRL
    GW_CONFIG -.->|Route| IS_CONSUMER
    BS_SVC -.->|Kafka| IS_CONSUMER
```

---

## Request Flow - Booking Process

```mermaid
sequenceDiagram
    autonumber
    participant C as 👤 Client
    participant GW as 🚪 API Gateway<br/>(8080)
    participant RL as ⏱️ Rate Limiter
    participant R as 🔴 Redis
    participant BS as 📝 Booking Service<br/>(8081)
    participant K as 📨 Kafka
    participant IS as 📦 Inventory Service<br/>(8082)
    participant DB as 🐘 PostgreSQL

    C->>GW: POST /api/bookings
    GW->>RL: Check Rate Limit
    RL->>R: Get/Set Request Count
    R-->>RL: Count OK ✓
    RL-->>GW: Allowed
    
    GW->>BS: Forward Request
    BS->>BS: Validate Request
    BS->>K: Publish BookingRequest
    Note over K: ticket-booking-topic
    BS-->>GW: 202 Accepted
    GW-->>C: 202 Accepted<br/>(Async Processing)
    
    K->>IS: Consume Message
    IS->>R: Acquire Distributed Lock
    R-->>IS: Lock Acquired ✓
    IS->>DB: Check Availability
    DB-->>IS: Tickets Available
    IS->>DB: Update Inventory<br/>(Optimistic Lock)
    IS->>DB: Create Booking Record
    IS->>R: Release Lock
    Note over IS: Booking Confirmed
```

---

## Data Model

```mermaid
erDiagram
    SECTION {
        Long id PK
        String name
        Integer totalSeats
        Integer availableSeats
        BigDecimal price
        Long version "Optimistic Lock"
    }
    
    BOOKING {
        UUID id PK
        String customerEmail
        Integer quantity
        String status "PENDING/CONFIRMED/FAILED"
        LocalDateTime createdAt
        Long sectionId FK
    }
    
    SECTION ||--o{ BOOKING : "has many"
```

---

## Infrastructure Topology

```mermaid
flowchart TB
    subgraph Docker Network ["🐳 Docker Network: ticketblitz-net"]
        subgraph Infrastructure ["Infrastructure Layer"]
            POSTGRES[(PostgreSQL<br/>tb-postgres<br/>5432)]
            REDIS[(Redis<br/>tb-redis<br/>6379)]
            KAFKA[Apache Kafka<br/>tb-kafka<br/>9092<br/>KRaft Mode]
        end
        
        subgraph Services ["Microservices Layer"]
            API_GW[API Gateway<br/>api-gateway<br/>8080]
            BOOK_SVC[Booking Service<br/>booking-service<br/>8081]
            INV_SVC[Inventory Service<br/>inventory-service<br/>8082]
        end
    end
    
    subgraph Volumes ["Persistent Volumes"]
        PG_VOL[(postgres_data)]
        KF_VOL[(kafka_data)]
    end
    
    POSTGRES --- PG_VOL
    KAFKA --- KF_VOL
    
    API_GW -->|depends_on| REDIS
    API_GW -->|depends_on| BOOK_SVC
    API_GW -->|depends_on| INV_SVC
    
    BOOK_SVC -->|depends_on| KAFKA
    
    INV_SVC -->|depends_on| KAFKA
    INV_SVC -->|depends_on| POSTGRES
    INV_SVC -->|depends_on| REDIS
    
    style Infrastructure fill:#e3f2fd
    style Services fill:#fff3e0
```

---

## Concurrency Control Strategy

```mermaid
flowchart TB
    subgraph "Layer 1: Application Level"
        REQ[Incoming Request]
        REDIS_LOCK[🔒 Redis Distributed Lock<br/>Fast, Atomic Operations]
    end
    
    subgraph "Layer 2: Database Level"
        OPTIMISTIC[🔐 Optimistic Locking<br/>@Version annotation]
        DB[(PostgreSQL)]
    end
    
    REQ --> REDIS_LOCK
    REDIS_LOCK -->|Lock Acquired| OPTIMISTIC
    REDIS_LOCK -->|Lock Failed| RETRY[Retry/Reject]
    OPTIMISTIC -->|Version Match| DB
    OPTIMISTIC -->|Version Mismatch| CONFLICT[Handle Conflict]
    
    style REDIS_LOCK fill:#DC382D,color:#fff
    style OPTIMISTIC fill:#336791,color:#fff
```

---

## Technology Stack

```mermaid
mindmap
  root((TicketBlitz))
    Backend
      Spring Boot 3.x
      Spring Cloud Gateway
      Spring Data JPA
      Spring Kafka
    Messaging
      Apache Kafka 3.7
      KRaft Mode
      3 Partitions
    Database
      PostgreSQL 16
      Optimistic Locking
      JPA/Hibernate
    Caching & Locking
      Redis Alpine
      Rate Limiting
      Distributed Locks
    Containerization
      Docker
      Docker Compose
      Multi-stage Builds
    Java Runtime
      Eclipse Temurin 21
      JRE for Runtime
```

---

## Service Dependencies Matrix

```mermaid
graph LR
    subgraph External["External Dependencies"]
        PG[PostgreSQL]
        RD[Redis]
        KF[Kafka]
    end
    
    subgraph Services["Microservices"]
        GW[API Gateway]
        BS[Booking Service]
        IS[Inventory Service]
    end
    
    GW -->|Rate Limiting| RD
    BS -->|Produce| KF
    IS -->|Consume| KF
    IS -->|Persistence| PG
    IS -->|Distributed Lock| RD
    
    GW -.->|Route| BS
    GW -.->|Route| IS
```

---

## Deployment Architecture

```mermaid
flowchart TB
    subgraph "Build Stage"
        SRC[Source Code]
        MVN[Maven Build<br/>maven:3.9-eclipse-temurin-21]
        JAR[JAR Artifact]
        
        SRC --> MVN --> JAR
    end
    
    subgraph "Runtime Stage"
        JRE[Eclipse Temurin 21 JRE]
        APP[Spring Boot App]
        
        JAR --> JRE --> APP
    end
    
    subgraph "Container Orchestration"
        DC[docker-compose.yml]
        NET[ticketblitz-net]
        VOL[Persistent Volumes]
        
        DC --> NET
        DC --> VOL
    end
    
    APP --> DC
```

---

## API Routes Configuration

```mermaid
flowchart LR
    subgraph "API Gateway Routes"
        direction TB
        R1["/api/bookings/**"]
        R2["/api/inventory/**"]
    end
    
    subgraph "Rate Limiting"
        RL[RequestRateLimiter<br/>10 req/sec<br/>Burst: 20]
    end
    
    subgraph "Services"
        BS["Booking Service<br/>http://booking-service:8081"]
        IS["Inventory Service<br/>http://inventory-service:8082"]
    end
    
    R1 --> RL --> BS
    R2 --> IS
```

---

## High Availability Considerations

```mermaid
flowchart TB
    subgraph "Current Setup (Dev/Test)"
        S1[Single Instance<br/>per Service]
        K1[Single Kafka Broker]
        P1[Single PostgreSQL]
        R1[Single Redis]
    end
    
    subgraph "Production Ready (Future)"
        S2[Multiple Instances<br/>Load Balanced]
        K2[Kafka Cluster<br/>3+ Brokers]
        P2[PostgreSQL<br/>Primary + Replicas]
        R2[Redis Cluster<br/>or Sentinel]
    end
    
    S1 -.->|Scale| S2
    K1 -.->|Scale| K2
    P1 -.->|Scale| P2
    R1 -.->|Scale| R2
```

---

## Port Summary

| Service | Internal Port | External Port | Description |
|---------|--------------|---------------|-------------|
| API Gateway | 8080 | 8080 | Entry point for all requests |
| Booking Service | 8081 | 8081 | Handles booking requests (async) |
| Inventory Service | 8082 | 8082 | Processes bookings, manages inventory |
| PostgreSQL | 5432 | 5432 | Persistent data storage |
| Redis | 6379 | 6379 | Caching and distributed locking |
| Kafka | 9092 | 9092 | Event streaming |

---

## Environment Variables

| Service | Variable | Description |
|---------|----------|-------------|
| API Gateway | SPRING_DATA_REDIS_HOST | Redis hostname |
| API Gateway | SPRING_DATA_REDIS_PORT | Redis port |
| Booking Service | SPRING_KAFKA_BOOTSTRAP_SERVERS | Kafka broker address |
| Inventory Service | SPRING_KAFKA_BOOTSTRAP_SERVERS | Kafka broker address |
| Inventory Service | SPRING_DATASOURCE_URL | PostgreSQL JDBC URL |
| Inventory Service | SPRING_DATA_REDIS_HOST | Redis hostname |

