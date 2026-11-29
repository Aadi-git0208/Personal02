const MINUTE = 60_000;
const CACHE_LIMIT = 24;
const cache = new Map();
const pending = new Map();
const nextRequest = new Map();
let configRequest;

export async function getMapConfig() {
    if (!configRequest) {
        configRequest = fetch(`${import.meta.env.BASE_URL}nearby-hospitals-config.json`, {
            cache: "no-cache",
            signal: AbortSignal.timeout(8_000)
        }).then(async (response) => {
            if (!response.ok) throw new Error("Map configuration is unavailable. Please try again.");
            const config = await response.json();
            const urls = [config.nominatimSearchUrl, config.overpassUrl, config.tileUrl, ...Object.values(config.overpassByCountry || {})];
            if (urls.some((url) => new URL(url).protocol !== "https:")) throw new Error("Map endpoints require HTTPS.");
            return config;
        }).catch(() => {
            configRequest = undefined;
            throw new Error("Map configuration is unavailable. Please try again.");
        });
    }
    return configRequest;
}

function reserveRequest(service, interval) {
    const now = Date.now();
    const key = `medicurex-nearby-${service}-next-request`;
    let sharedNext = 0;
    try { sharedNext = Number(localStorage.getItem(key)) || 0; } catch { /* Storage may be disabled. */ }
    const start = Math.max(now, nextRequest.get(service) || 0, sharedNext);
    const next = start + interval;
    nextRequest.set(service, next);
    try { localStorage.setItem(key, String(next)); } catch { /* Use the in-memory limit. */ }
    return new Promise((resolve) => setTimeout(resolve, start - now));
}

function cachedRequest(key, ttl, load) {
    const entry = cache.get(key);
    if (entry?.expires > Date.now()) return Promise.resolve(entry.value);
    if (pending.has(key)) return pending.get(key);

    const request = load().then((value) => {
        cache.delete(key);
        cache.set(key, { value, expires: Date.now() + ttl });
        if (cache.size > CACHE_LIMIT) cache.delete(cache.keys().next().value);
        return value;
    }).finally(() => pending.delete(key));
    pending.set(key, request);
    return request;
}

async function requestJson(url, service, interval, timeout) {
    const name = service === "nominatim" ? "Location search" : "Facility search";
    await reserveRequest(service, interval);
    let response;
    try {
        response = await fetch(url, {
            signal: AbortSignal.timeout(timeout),
            referrerPolicy: "origin"
        });
    } catch (error) {
        if (error.name === "TimeoutError") throw new Error(`${name} timed out. Please try again.`);
        throw new Error(`${name} could not connect. Check your connection and try again.`);
    }
    if (response.status === 429) {
        const header = response.headers.get("Retry-After");
        const delay = (Number(header) * 1000) || (Date.parse(header) - Date.now()) || interval;
        nextRequest.set(service, Math.max(nextRequest.get(service), Date.now() + delay));
        throw new Error(`${name} is busy. Please wait a moment before trying again.`);
    }
    if (!response.ok) throw new Error(`${name} is temporarily unavailable. Please try again.`);
    try {
        return await response.json();
    } catch {
        throw new Error(`${name} returned an unreadable response. Please try again.`);
    }
}

function coordinates(lat, lon) {
    if (lat == null || lon == null || lat === "" || lon === "") return null;
    const latitude = Number(lat);
    const longitude = Number(lon);
    return Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180 ? [latitude, longitude] : null;
}

export async function searchLocations(input) {
    const { nominatimSearchUrl } = await getMapConfig();
    const query = input.trim().replace(/\s+/g, " ");
    const url = new URL(nominatimSearchUrl);
    url.searchParams.set("q", query);
    url.searchParams.set("format", "jsonv2");
    url.searchParams.set("limit", "5");
    url.searchParams.set("addressdetails", "1");

    return cachedRequest(`places:${nominatimSearchUrl}:${query.toLowerCase()}`, 60 * MINUTE, async () => {
        const data = await requestJson(url, "nominatim", 1_100, 12_000);
        if (!Array.isArray(data)) throw new Error("Location search returned an unexpected response. Please try again.");
        return data.flatMap((place) => {
            const position = coordinates(place.lat, place.lon);
            if (!position || !place.display_name) return [];
            return [{ id: place.place_id, label: place.display_name, position, countryCode: place.address?.country_code }];
        });
    });
}

function distanceKm([originLat, originLon], [lat, lon]) {
    const radians = Math.PI / 180;
    const deltaLat = (lat - originLat) * radians;
    const deltaLon = (lon - originLon) * radians;
    const a = Math.sin(deltaLat / 2) ** 2 + Math.cos(originLat * radians) *
        Math.cos(lat * radians) * Math.sin(deltaLon / 2) ** 2;
    return 6371 * 2 * Math.asin(Math.sqrt(Math.min(1, a)));
}

function websiteUrl(tags) {
    const raw = (tags["contact:website"] || tags.website || "").split(";")[0].trim();
    if (!raw) return null;
    try {
        const url = new URL(/^[a-z][a-z\d+.-]*:/i.test(raw) ? raw : `https://${raw}`);
        return ["http:", "https:"].includes(url.protocol) && !url.username && !url.password ? url.href : null;
    } catch {
        return null;
    }
}

function facilityAddress(tags) {
    const street = [tags["addr:housenumber"], tags["addr:street"] || tags["addr:place"]].filter(Boolean).join(" ");
    const locality = tags["addr:suburb"] || tags["addr:neighbourhood"];
    const city = tags["addr:city"] || tags["addr:town"] || tags["addr:village"];
    return tags["addr:full"] || [...new Set([street, locality, city, tags["addr:postcode"]].filter(Boolean))].join(", ");
}

export async function searchFacilities({ position, countryCode }, radius) {
    const config = await getMapConfig();
    const overpassUrl = config.overpassByCountry?.[countryCode] || config.overpassUrl;
    const area = `around:${radius * 1000},${position.join(",")}`;
    const selectors = ["amenity", "healthcare"].flatMap((key) => ["hospital", "clinic"].map(
        (type) => `nwr["${key}"="${type}"](${area});`
    ));
    const url = new URL(overpassUrl);
    url.searchParams.set("data", `[out:json][timeout:20];(${selectors.join("")});out center;`);

    return cachedRequest(`facilities:${overpassUrl}:${area}`, 15 * MINUTE, async () => {
        const data = await requestJson(url, "overpass", 3_000, 32_000);
        if (data?.remark || !Array.isArray(data?.elements)) {
            throw new Error("Facility search returned incomplete results. Try again or use a smaller radius.");
        }
        const facilities = new Map();
        for (const element of data.elements) {
            const tags = element.tags || {};
            const point = element.center || element;
            const facilityPosition = coordinates(point.lat, point.lon);
            const hospital = tags.amenity === "hospital" || tags.healthcare === "hospital";
            const clinic = tags.amenity === "clinic" || tags.healthcare === "clinic";
            if (!facilityPosition || (!hospital && !clinic)) continue;
            const distance = distanceKm(position, facilityPosition);
            if (distance > radius) continue;
            const type = hospital ? "hospital" : "clinic";
            const id = `${element.type}/${element.id}`;
            facilities.set(id, {
                id, type, distance, position: facilityPosition,
                name: tags.name || tags["name:en"] || (hospital ? "Unnamed hospital" : "Unnamed clinic"),
                address: facilityAddress(tags),
                phone: tags["contact:phone"] || tags.phone || tags["contact:mobile"] || tags.mobile || "",
                website: websiteUrl(tags)
            });
        }
        return [...facilities.values()].sort((a, b) => a.distance - b.distance || a.name.localeCompare(b.name));
    });
}
