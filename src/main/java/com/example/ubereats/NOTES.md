# HLD: Uber Eats Homepage (Geohashing, Schemas & SQL vs NoSQL)

![HLD: Uber Eats Homepage — Geohash & SQL Architecture](./ubereats-infographic.svg)

**Package:** `com.example.ubereats`  
**Reference Code:** `GeohashDemo.java`  
**Tests:** `src/test/java/com/example/ubereats/GeohashDemoTest.java`

## 1. Requirements
Return a ranked, paginated list of **open, nearby restaurants** with ETA, delivery fee, rating, and cuisine filters for a user location `(lat, lon)`.
- Read-heavy homepage traffic (`p99 < 150–200 ms`).
- Accurate open/closed status and order-safe menu/pricing consistency.

## 2. Geohashing for nearby discovery
1. **Encode `(lat, lon)` into a Base32 geohash string.**
   - Precision `5`: ~`4.9 km × 4.9 km` cell.
   - Precision `6`: ~`1.2 km × 0.6 km` cell (good default for dense cities).
2. **Query all 9 cells (center + 8 neighbors).**
   - A restaurant 50 meters away can sit in an adjacent cell across a boundary.
   - `GeohashDemo.centerAndNeighbors()` solves this boundary bug.
3. **Why Geohash vs alternatives?**
   - **Geohash:** simple string prefix index in SQL/Redis, fast neighbor lookup.
   - **QuadTree:** handles uneven density well, harder to shard and cache simply.
   - **Uber H3 (hexagons):** uniform neighbor distances, great for dynamic pricing and dispatch heatmaps.

## 3. Core SQL schema (PostgreSQL + PostGIS)
```sql
CREATE TABLE restaurants (
  id              BIGINT PRIMARY KEY,
  name            TEXT NOT NULL,
  cuisine_type    TEXT NOT NULL,
  lat             DOUBLE PRECISION NOT NULL,
  lon             DOUBLE PRECISION NOT NULL,
  geohash6        CHAR(6) NOT NULL,
  location        GEOGRAPHY(POINT, 4326) NOT NULL,
  rating          NUMERIC(2,1) DEFAULT 0.0,
  price_tier      SMALLINT NOT NULL,
  is_active       BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at      TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_restaurants_geo6 ON restaurants (geohash6, is_active, rating DESC);
CREATE INDEX idx_restaurants_spatial ON restaurants USING GIST (location);

CREATE TABLE restaurant_hours (
  restaurant_id   BIGINT REFERENCES restaurants(id),
  day_of_week     SMALLINT NOT NULL, -- 0..6
  open_minute     SMALLINT NOT NULL,
  close_minute    SMALLINT NOT NULL,
  PRIMARY KEY (restaurant_id, day_of_week, open_minute)
);

CREATE TABLE menu_items (
  id              BIGINT PRIMARY KEY,
  restaurant_id   BIGINT NOT NULL REFERENCES restaurants(id),
  name            TEXT NOT NULL,
  price_cents     INT NOT NULL,
  is_available    BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE INDEX idx_menu_restaurant ON menu_items (restaurant_id, is_available);

CREATE TABLE orders (
  id              BIGINT PRIMARY KEY,
  user_id         BIGINT NOT NULL,
  restaurant_id   BIGINT NOT NULL REFERENCES restaurants(id),
  status          TEXT NOT NULL,
  total_cents     INT NOT NULL,
  created_at      TIMESTAMPTZ NOT NULL
);
```

## 4. Defending SQL over NoSQL
Choose **PostgreSQL (+ PostGIS)** as the source of truth because:
1. **Complex homepage filters work naturally.** Filter by `geohash6 IN (9 cells)`, `is_active`, `cuisine_type`, `rating`, `price_tier`, and join `restaurant_hours` cleanly with B-Tree and GiST indexes.
2. **ACID transactions protect orders and pricing.** Checkout must atomically validate availability, price, coupons, and order creation. NoSQL makes multi-entity consistency harder.
3. **Strong schema prevents bad catalog data.** Foreign keys and constraints enforce valid hours, positive prices, and clean merchant updates.
4. **Proven read scaling.** Restaurant writes are low compared to reads. Scale homepage reads with **Redis geo-cell caching + PostgreSQL read replicas** partitioned by city/region.
5. **Use NoSQL only where it fits best:**
   - **Redis:** cache `(geohash6, filterKey)` candidate lists and short-lived ETAs.
   - **Clickstream / telemetry (Kafka -> Cassandra/ClickHouse):** append-only impression and click events for ranking ML.

## 5. Homepage request flow
1. API Gateway → Homepage Service computes `geohash6` + 8 neighbors (9 cells).
2. Check **Redis** for cached candidate restaurant IDs per cell (TTL 30–120 s). On miss, query PostgreSQL read replica and populate Redis.
3. Filter open restaurants, compute/fetch batched ETAs, and rank candidates (distance, ETA, rating, personalization).
4. Return paginated cards. If the ranking or ETA service times out, fall back to cached distance + rating order.
