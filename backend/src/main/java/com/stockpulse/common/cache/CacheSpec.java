package com.stockpulse.common.cache;

import java.time.Duration;

/**
 * A cache a module wants, declared as a bean. A cache holds values of one type, so that they can
 * be written as plain JSON of that type when the store is shared.
 *
 * @param timeToLive how long a value is served at most; zero switches the cache off
 */
public record CacheSpec(String name, Class<?> valueType, Duration timeToLive) {
}
