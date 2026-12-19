# HLD: Distributed URL Shortener (Multi-Region & ID Generation)

![HLD: Distributed URL Shortener](./url-shortener-infographic.svg)

**Package:** `com.example.urlshortener`  
**Reference Code:** `Base62IdEncoder.java`  
**Tests:** `src/test/java/com/example/urlshortener/Base62IdEncoderTest.java`

## 1. Requirements and scale
- Shorten long URLs to 6–8 Base62 characters (`62^7 ≈ 3.5 trillion` unique codes).
- Read-heavy traffic (for example, `100:1` read-to-write ratio).
- Target redirect latency: `p99 < 20–50 ms` globally.

## 2. ID generation strategies compared
| Strategy | Pros | Cons |
|---|---|---|
| **Snowflake + Region Bits (used here)** | No central bottleneck, zero cross-region collisions, time-ordered | Clock skew needs NTP + guard |
| **DB Range Allocation** | Simple, sequential | Coordinator hop when range runs out |
| **Key Generation Service (KGS)** | Pre-generated random codes, no predictable IDs | Extra service to keep highly available |
| **Hash (MD5/SHA) + Collision Check** | Same URL gets same code | Requires collision lookup/retry on write |

Bit layout in `Base62IdEncoder.SnowflakeIdGenerator`:
`41 bits timestamp | 5 bits regionId (0..31) | 5 bits workerId (0..31) | 12 bits sequence (4096/ms)`

## 3. Multi-region replication architecture
1. **Geo-DNS routing:** send each user to the nearest region (`us-east`, `eu-west`, `ap-south`).
2. **Active-active writes:** every region generates globally unique IDs locally because `regionId` bits are distinct. No cross-region lock is needed on writes.
3. **Async cross-region replication:** replicate `{shortCode, longUrl, expiresAt}` to all other regions via multi-region DB replication or Kafka.
4. **Global read edge:** serve hot redirects from **CDN / Redis** close to users.
5. **Handle read-after-write before replication finishes:** if a new code misses locally, fall back once to the origin region (encode `regionId` in the code or metadata).

## 4. Redirect & operational choices
- **`301` (Permanent):** browser caches it (lower server load, misses click analytics).
- **`302` (Temporary):** browser always hits the service (accurate click analytics and link updates).
- **Add-ons:** custom alias check, TTL expiration, per-IP rate limiting, and async Kafka click analytics.
