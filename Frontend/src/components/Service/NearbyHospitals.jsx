import { useEffect, useState } from "react";
import { Circle, MapContainer, Marker, Popup, TileLayer, useMap } from "react-leaflet";
import { divIcon, latLng } from "leaflet";
import { FiArrowUpRight, FiMapPin, FiSearch } from "react-icons/fi";
import "leaflet/dist/leaflet.css";
import Card from "../ui/Card";
import { getMapConfig, searchFacilities, searchLocations } from "../../api/nearbyFacilities";
import "./NearbyHospitals.css";

const RADII = [2, 5, 10, 20];
const FILTERS = { all: "All", hospital: "Hospitals", clinic: "Clinics" };
const LABELS = { hospital: "Hospital", clinic: "Clinic", location: "Selected location" };
const ATTRIBUTION = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors';
const MARKERS = Object.fromEntries(Object.entries({ hospital: "H", clinic: "+", location: "●" }).map(([type, symbol]) => [
    type, divIcon({ className: `nearby-marker nearby-marker--${type}`, html: symbol, iconSize: [30, 30], iconAnchor: [15, 15] })
]));

function MapView({ position, radius }) {
    const map = useMap();
    useEffect(() => {
        map.fitBounds(latLng(position).toBounds(radius * 2000), { padding: [20, 20], maxZoom: 14, animate: false });
    }, [map, position, radius]);
    return null;
}

function FacilityMap({ location, radius, facilities, tileUrl }) {
    const [tileError, setTileError] = useState(false);
    const [tileAttempt, setTileAttempt] = useState(0);

    return (
        <section className="nearby-map-panel" aria-label="Nearby facility map">
            <MapContainer className="nearby-map" center={location.position} zoom={12} scrollWheelZoom={false}>
                <MapView position={location.position} radius={radius} />
                <TileLayer key={tileAttempt} url={tileUrl} attribution={ATTRIBUTION} referrerPolicy="origin"
                    eventHandlers={{ tileerror: () => setTileError(true), loading: () => setTileError(false) }} />
                <Circle center={location.position} radius={radius * 1000} pathOptions={{ color: "#596854", weight: 1, fillOpacity: 0.06 }} />
                <Marker position={location.position} icon={MARKERS.location} title={LABELS.location} zIndexOffset={100}>
                    <Popup><strong>{LABELS.location}</strong><br />{location.label}</Popup>
                </Marker>
                {facilities.map((facility) => (
                    <Marker key={facility.id} position={facility.position} icon={MARKERS[facility.type]}
                        title={`${facility.name} (${LABELS[facility.type]})`}>
                        <Popup><strong>{facility.name}</strong><br />{LABELS[facility.type]} · {facility.distance.toFixed(1)} km away</Popup>
                    </Marker>
                ))}
            </MapContainer>
            <ul className="nearby-map-legend" aria-label="Map markers">
                {Object.entries(LABELS).map(([type, label]) => (
                    <li key={type}><span className={`nearby-marker--${type}`} aria-hidden="true" />{label}</li>
                ))}
            </ul>
            {tileError && (
                <div className="nearby-message" role="status">
                    <p>Some map tiles could not load. You can still use the facility list.</p>
                    <button type="button" className="nearby-button" onClick={() => setTileAttempt((attempt) => attempt + 1)}>Retry map</button>
                </div>
            )}
        </section>
    );
}

function FacilityCard({ facility, origin }) {
    const directions = new URL("https://www.google.com/maps/dir/");
    directions.search = new URLSearchParams({ api: "1", origin: origin.join(","), destination: facility.position.join(",") });
    const dialable = facility.phone.split(";")[0].replace(/[^\d+]/g, "");

    return (
        <Card className="nearby-facility" hoverable={false}>
            <div className="nearby-facility-meta">
                <span><i className={`nearby-marker--${facility.type}`} aria-hidden="true" />{LABELS[facility.type]}</span>
                <span>≈ {facility.distance.toFixed(1)} km</span>
            </div>
            <h3>{facility.name}</h3>
            <p>{facility.address || "Address unavailable"}</p>
            {facility.phone && <p>Phone {dialable ? <a href={`tel:${dialable}`}>{facility.phone}</a> : facility.phone}</p>}
            <div className="nearby-facility-actions">
                <a className="nearby-button" href={directions.href} target="_blank" rel="noopener noreferrer">
                    Get Directions <FiArrowUpRight aria-hidden="true" />
                </a>
                {facility.website && <a href={facility.website} target="_blank" rel="noopener noreferrer">Website <FiArrowUpRight aria-hidden="true" /></a>}
            </div>
        </Card>
    );
}

export default function NearbyHospitals({ embedded = false }) {
    const [input, setInput] = useState("");
    const [submitted, setSubmitted] = useState("");
    const [location, setLocation] = useState(null);
    const [places, setPlaces] = useState([]);
    const [facilities, setFacilities] = useState([]);
    const [filter, setFilter] = useState("all");
    const [radius, setRadius] = useState(5);
    const [appliedRadius, setAppliedRadius] = useState(5);
    const [tileUrl, setTileUrl] = useState(null);
    const [phase, setPhase] = useState("idle");
    const [error, setError] = useState(null);
    const busy = phase === "locating" || phase === "loading";
    const results = facilities.filter((facility) => filter === "all" || facility.type === filter);

    async function loadFacilities(place, distance) {
        setLocation(place);
        setAppliedRadius(distance);
        setFacilities([]);
        setError(null);
        setPhase("loading");
        try {
            setFacilities(await searchFacilities(place, distance));
            setPhase("ready");
        } catch (failure) {
            setError({ message: failure.message, source: "facilities" });
            setPhase("error");
        }
    }

    async function findLocation(value) {
        setSubmitted(value);
        setError(null);
        setLocation(null);
        setPlaces([]);
        setFilter("all");
        setPhase("locating");
        try {
            const config = await getMapConfig();
            setTileUrl(config.tileUrl);
            const matches = await searchLocations(value);
            setPlaces(matches);
            if (matches.length === 1) await loadFacilities(matches[0], radius);
            else setPhase(matches.length ? "choose" : "no-match");
        } catch (failure) {
            setError({ message: failure.message, source: "location" });
            setPhase("error");
        }
    }

    function onSubmit(event) {
        event.preventDefault();
        const value = input.trim();
        if (value && !busy) void findLocation(value);
    }

    function retry() {
        if (error.source === "location") void findLocation(submitted);
        else void loadFacilities(location, appliedRadius);
    }

    const Wrapper = embedded ? "section" : "main";

    return (
        <Wrapper className={`nearby-page${embedded ? " nearby-page--embedded" : ""}`} aria-labelledby="nearby-title">
            <header className="nearby-header">
                <h1 id="nearby-title">Nearby Hospitals &amp; Clinics</h1>
                <p>Search by city, locality, address or PIN code to find nearby care.</p>
            </header>

            <Card className="nearby-search" hoverable={false}>
                <form onSubmit={onSubmit}>
                    <label htmlFor="nearby-location">Search location</label>
                    <div className="nearby-search-row">
                        <input id="nearby-location" type="search" value={input} onChange={(event) => setInput(event.target.value)}
                            placeholder="e.g. Indiranagar, Bengaluru or 560038" maxLength={200} autoComplete="off" required />
                        <button type="submit" className="nearby-button nearby-button--primary" disabled={busy || !input.trim()}>
                            <FiSearch aria-hidden="true" /> Search
                        </button>
                    </div>
                    <p className="nearby-note">Search text goes to Nominatim and the selected coordinates go to Overpass. Avoid entering personal or confidential information.</p>
                </form>

                {phase === "locating" && <p className="nearby-message" role="status">Searching for locations…</p>}
                {phase === "no-match" && <p className="nearby-message" role="status">No locations matched “{submitted}”. Try adding a state, country or PIN code.</p>}
                {places.length > 1 && (
                    <div className="nearby-choices" aria-label="Matching locations">
                        <h2>Choose a matching location</h2>
                        <ul>{places.map((place) => (
                            <li key={place.id}>
                                <button type="button" aria-pressed={location?.id === place.id} disabled={busy}
                                    onClick={() => void loadFacilities(place, radius)}>
                                    <FiMapPin aria-hidden="true" /> {place.label}
                                </button>
                            </li>
                        ))}</ul>
                    </div>
                )}
            </Card>

            {error && (
                <div className="nearby-message nearby-message--error">
                    <p role="alert">{error.message}</p>
                    <button type="button" className="nearby-button" onClick={retry}>Retry {error.source === "location" ? "location" : "facility"} search</button>
                </div>
            )}

            <p className="nearby-note nearby-disclaimer">
                Distances are approximate and measured in a straight line. Facility information may be incomplete or outdated.
                Check details directly with the facility before visiting. Data by <a href="https://www.openstreetmap.org/copyright">OpenStreetMap contributors</a>.
            </p>

            <div className="nearby-toolbar">
                {location && (
                    <div className="nearby-location-label">
                        <FiMapPin aria-hidden="true" /> <p>{location.label}</p>
                    </div>
                )}
                <form className="nearby-radius" onSubmit={(event) => {
                    event.preventDefault();
                    if (location && !busy && radius !== appliedRadius) void loadFacilities(location, radius);
                }}>
                    <label htmlFor="nearby-radius">Search radius</label>
                    <select id="nearby-radius" value={radius} disabled={busy} onChange={(event) => setRadius(Number(event.target.value))}>
                        {RADII.map((distance) => <option key={distance} value={distance}>{distance} km</option>)}
                    </select>
                    {location && <button type="submit" className="nearby-button" disabled={busy || radius === appliedRadius}>Apply</button>}
                </form>
            </div>

            {location && (
                <div className="nearby-results">
                    <FacilityMap location={location} radius={appliedRadius} facilities={results} tileUrl={tileUrl} />
                    <section className="nearby-results-list" aria-labelledby="nearby-results-title">
                        <h2 id="nearby-results-title">Facilities within {appliedRadius} km</h2>
                        <div className="nearby-filters" role="group" aria-label="Facility type">
                            {Object.entries(FILTERS).map(([value, label]) => (
                                <button type="button" className="nearby-button" key={value} aria-pressed={filter === value}
                                    onClick={() => setFilter(value)}>{label}</button>
                            ))}
                        </div>
                        <div role="status">
                            {phase === "loading" && <p className="nearby-message">Looking for hospitals and clinics…</p>}
                            {phase === "ready" && (
                                <p className="nearby-note">{results.length ? `${results.length} found · Nearest first` :
                                    facilities.length ? `No ${FILTERS[filter].toLowerCase()} in these results. Try All or a wider radius.` :
                                        "No hospitals or clinics were found. Try a wider radius or another location."}</p>
                            )}
                        </div>
                        <ul className="nearby-facility-list">
                            {results.map((facility) => <li key={facility.id}><FacilityCard facility={facility} origin={location.position} /></li>)}
                        </ul>
                    </section>
                </div>
            )}
        </Wrapper>
    );
}
