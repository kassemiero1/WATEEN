import CoreLocation
import SwiftUI
import WateenCore

/// A saved place used for sun times. Stored locally only.
struct SavedPlace: Codable, Equatable {
    var name: String
    var latitude: Double
    var longitude: Double

    var coordinates: Coordinates { .init(latitude: latitude, longitude: longitude) }
}

struct CityPreset: Identifiable, Hashable {
    let name: String
    let latitude: Double
    let longitude: Double
    var id: String { name }

    static let all: [CityPreset] = [
        .init(name: "Beirut", latitude: 33.8938, longitude: 35.5018),
        .init(name: "Makkah", latitude: 21.4225, longitude: 39.8262),
        .init(name: "Madinah", latitude: 24.4672, longitude: 39.6024),
        .init(name: "Riyadh", latitude: 24.7136, longitude: 46.6753),
        .init(name: "Dubai", latitude: 25.2048, longitude: 55.2708),
        .init(name: "Doha", latitude: 25.2854, longitude: 51.5310),
        .init(name: "Kuwait City", latitude: 29.3759, longitude: 47.9774),
        .init(name: "Cairo", latitude: 30.0444, longitude: 31.2357),
        .init(name: "Amman", latitude: 31.9454, longitude: 35.9284),
        .init(name: "Damascus", latitude: 33.5138, longitude: 36.2765),
        .init(name: "Baghdad", latitude: 33.3152, longitude: 44.3661),
        .init(name: "Istanbul", latitude: 41.0082, longitude: 28.9784),
        .init(name: "Karachi", latitude: 24.8607, longitude: 67.0011),
        .init(name: "Kuala Lumpur", latitude: 3.1390, longitude: 101.6869),
        .init(name: "London", latitude: 51.5072, longitude: -0.1276),
        .init(name: "Paris", latitude: 48.8566, longitude: 2.3522),
        .init(name: "Berlin", latitude: 52.5200, longitude: 13.4050),
        .init(name: "New York", latitude: 40.7128, longitude: -74.0060),
        .init(name: "Toronto", latitude: 43.6532, longitude: -79.3832),
        .init(name: "Sydney", latitude: -33.8688, longitude: 151.2093),
    ]
}

/// One-shot location fix (works over Wi-Fi, no mobile data needed).
/// The fix is saved and reused; Wateen never tracks location in the background.
@MainActor
final class LocationStore: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published private(set) var place: SavedPlace?
    @Published private(set) var isLocating = false
    @Published private(set) var errorMessage: String?

    private let manager = CLLocationManager()
    private let key = "wateen.place"

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyKilometer
        if let data = UserDefaults.standard.data(forKey: key),
           let saved = try? JSONDecoder().decode(SavedPlace.self, from: data) {
            place = saved
        }
    }

    func set(_ newPlace: SavedPlace) {
        place = newPlace
        if let data = try? JSONEncoder().encode(newPlace) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }

    func useCurrentLocation() {
        errorMessage = nil
        isLocating = true
        switch manager.authorizationStatus {
        case .notDetermined: manager.requestWhenInUseAuthorization()
        case .denied, .restricted:
            isLocating = false
            errorMessage = "Location is off for Wateen. Pick a city, or allow location in Settings."
        default: manager.requestLocation()
        }
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        Task { @MainActor in
            guard isLocating else { return }
            switch manager.authorizationStatus {
            case .authorizedWhenInUse, .authorizedAlways: manager.requestLocation()
            case .denied, .restricted:
                isLocating = false
                errorMessage = "Location is off for Wateen. Pick a city, or allow location in Settings."
            default: break
            }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let loc = locations.last else { return }
        Task { @MainActor in
            isLocating = false
            var name = "Current location"
            if let mark = try? await CLGeocoder().reverseGeocodeLocation(loc).first {
                name = mark.locality ?? mark.administrativeArea ?? name
            }
            set(SavedPlace(name: name, latitude: loc.coordinate.latitude, longitude: loc.coordinate.longitude))
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in
            isLocating = false
            errorMessage = "Couldn't get a location fix. Try again, or pick a city."
        }
    }
}
