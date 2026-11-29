import { FiMapPin } from "react-icons/fi";
import { Link } from "react-router-dom";
import Card from "../ui/Card";
import "./ServiceSection.css";

export default function Services() {
    return (
        <main className="services-directory">
            <h1>Our Services</h1>
            <Card className="services-directory-card" hoverable={false}>
                <FiMapPin aria-hidden="true" />
                <h2><Link to="/nearby-hospitals">Nearby Hospitals &amp; Clinics</Link></h2>
                <p>Search around a city, locality, address or PIN code.</p>
            </Card>
        </main>
    );
}
