import Core
import Foundation

// MARK: - Spoken replies
//
// Helpers compartidos entre AppleShortcutRunner (iOS) y WatchShortcutRunner (watchOS).
// El núcleo KMP devuelve datos estructurados (`AssistantAnswer`); aquí se convierten a un
// modelo Swift sin dependencias (`BiziAnswer`) y se redactan con textos localizados
// (`Localizable.strings`, claves `speech.*`). Orden de la frase: estación, dato principal,
// dato secundario, frescura.

/// Disponibilidad de una estación junto con la fiabilidad del dato.
struct BiziAvailability: Equatable {
    var stationName: String
    var bikes: Int
    var slots: Int
    var distanceMeters: Int = 0
    /// El último refresco falló: el dato viene de una actualización anterior.
    var isOffline = false
    /// El dato es lo bastante antiguo como para no presentarlo como actual.
    var isStale = false
    var ageMinutes: Int?

    func markingOffline(_ offline: Bool) -> BiziAvailability {
        var copy = self
        copy.isOffline = isOffline || offline
        return copy
    }
}

enum BiziAnswer: Equatable {
    case status(BiziAvailability)
    case bikes(BiziAvailability)
    case slots(BiziAvailability)
    case nearest(BiziAvailability, requiresBikes: Bool, requiresSlots: Bool, outsideRadius: Bool, radiusMeters: Int)
    case noNearest(requiresBikes: Bool, requiresSlots: Bool)
    case routeOpening(stationName: String)
    case favorites(totalCount: Int, names: [String])
    case noFavorites
    case noLocation
    case stationNotFound
    case dataUnavailable

    /// Marca la respuesta como no actual cuando el refresco previo falló.
    func markingOffline(_ offline: Bool) -> BiziAnswer {
        guard offline else { return self }
        switch self {
        case let .status(a): return .status(a.markingOffline(true))
        case let .bikes(a): return .bikes(a.markingOffline(true))
        case let .slots(a): return .slots(a.markingOffline(true))
        case let .nearest(a, bikes, slots, outside, radius):
            return .nearest(a.markingOffline(true), requiresBikes: bikes, requiresSlots: slots, outsideRadius: outside, radiusMeters: radius)
        default: return self
        }
    }
}

struct BiziAssistantReply: Equatable {
    var answer: BiziAnswer
    var highlightedStationId: String?
}

// MARK: - Core bridging

extension BiziAvailability {
    init(core a: AssistantAvailability) {
        self.init(
            stationName: a.stationName,
            bikes: Int(a.bikesAvailable),
            slots: Int(a.slotsFree),
            distanceMeters: Int(a.distanceMeters),
            isOffline: a.isOffline,
            isStale: a.isStale,
            ageMinutes: a.ageKnown ? Int(a.ageMinutes) : nil
        )
    }
}

extension BiziAssistantReply {
    init(core resolution: AssistantResolution) {
        self.init(
            answer: BiziAnswer(core: resolution.answer),
            highlightedStationId: resolution.highlightedStationId
        )
    }
}

extension BiziAnswer {
    init(core answer: any AssistantAnswer) {
        switch answer {
        case let a as AssistantAnswer.Status:
            self = .status(BiziAvailability(core: a.availability))
        case let a as AssistantAnswer.Bikes:
            self = .bikes(BiziAvailability(core: a.availability))
        case let a as AssistantAnswer.Slots:
            self = .slots(BiziAvailability(core: a.availability))
        case let a as AssistantAnswer.Nearest:
            self = .nearest(
                BiziAvailability(core: a.availability),
                requiresBikes: a.requiresBikes,
                requiresSlots: a.requiresSlots,
                outsideRadius: a.outsideRadius,
                radiusMeters: Int(a.radiusMeters)
            )
        case let a as AssistantAnswer.NoNearest:
            self = .noNearest(requiresBikes: a.requiresBikes, requiresSlots: a.requiresSlots)
        case let a as AssistantAnswer.RouteOpening:
            self = .routeOpening(stationName: a.stationName)
        case let a as AssistantAnswer.Favorites:
            self = .favorites(totalCount: Int(a.totalCount), names: a.names)
        case is AssistantAnswer.NoFavorites:
            self = .noFavorites
        case is AssistantAnswer.NoLocation:
            self = .noLocation
        case is AssistantAnswer.StationNotFound:
            self = .stationNotFound
        default:
            self = .dataUnavailable
        }
    }
}

// MARK: - Localised phrasing

enum BiziSpeech {
    /// Búsqueda de textos; los tests la sustituyen para no depender del idioma del simulador.
    static var lookup: (String) -> String = { key in
        NSLocalizedString(key, comment: "")
    }

    static func text(_ key: String, _ args: CVarArg...) -> String {
        String(format: lookup(key), arguments: args)
    }

    // MARK: Pieces

    static func bikesNoun(_ count: Int) -> String {
        count == 1 ? text("speech.noun.bike.one") : text("speech.noun.bike.many", count)
    }

    static func slotsNoun(_ count: Int) -> String {
        count == 1 ? text("speech.noun.slot.one") : text("speech.noun.slot.many", count)
    }

    /// "300 metros" (redondeado a decenas) o "1,2 kilómetros" desde 1000 m.
    static func lengthPhrase(_ meters: Int) -> String {
        let rounded = max(10, ((meters + 5) / 10) * 10)
        if rounded < 1000 { return text("speech.length.m", rounded) }
        let tenths = (meters + 50) / 100
        if tenths % 10 == 0 {
            let km = tenths / 10
            return km == 1 ? text("speech.length.km1") : text("speech.length.kmN", km)
        }
        return text("speech.length.km", tenths / 10, tenths % 10)
    }

    static func distancePhrase(_ meters: Int) -> String {
        text("speech.distance.at", lengthPhrase(meters))
    }

    static func agoPhrase(minutes: Int) -> String {
        let m = max(1, minutes)
        if m < 60 { return m == 1 ? text("speech.ago.minute") : text("speech.ago.minutes", m) }
        let hours = m / 60
        return hours == 1 ? text("speech.ago.hour") : text("speech.ago.hours", hours)
    }

    static func joined(_ names: [String]) -> String {
        guard names.count > 1, let last = names.last else { return names.first ?? "" }
        return names.dropLast().joined(separator: ", ") + " " + text("speech.list.and") + " " + last
    }

    // MARK: Answers

    static func spoken(_ answer: BiziAnswer, onWatch: Bool = false) -> String {
        switch answer {
        case let .status(a): return status(a)
        case let .bikes(a): return single(a, noun: bikesNoun(a.bikes)) { liveBikes(a) }
        case let .slots(a): return single(a, noun: slotsNoun(a.slots)) { liveSlots(a) }
        case let .nearest(a, bikes, slots, outside, radius):
            return nearest(a, requiresBikes: bikes, requiresSlots: slots, outsideRadius: outside, radiusMeters: radius)
        case let .noNearest(bikes, slots):
            return text(bikes ? "speech.nearest.none.bikes" : slots ? "speech.nearest.none.slots" : "speech.nearest.none.any")
        case let .routeOpening(name):
            return text(onWatch ? "speech.route.watch.opening" : "speech.route.opening", name)
        case let .favorites(count, names): return favorites(count: count, names: names, onWatch: onWatch)
        case .noFavorites: return text(onWatch ? "speech.watch.favorites.none" : "speech.favorites.none")
        case .noLocation: return text("speech.error.location")
        case .stationNotFound: return text("speech.station.notFound")
        case .dataUnavailable: return text(onWatch ? "speech.watch.error.data" : "speech.error.data")
        }
    }

    static func savedPlaceNotSet(_ savedPlace: String) -> String {
        text(savedPlace == "trabajo" ? "speech.saved.notSet.work" : "speech.saved.notSet.home")
    }

    private static func status(_ a: BiziAvailability) -> String {
        if a.isOffline {
            return text("speech.offline", a.stationName, bikesNoun(a.bikes), slotsNoun(a.slots))
        }
        if a.isStale {
            if let age = a.ageMinutes {
                return text("speech.stale", a.stationName, bikesNoun(a.bikes), slotsNoun(a.slots), agoPhrase(minutes: age))
            }
            return text("speech.staleUnknown", a.stationName, bikesNoun(a.bikes), slotsNoun(a.slots))
        }
        let bikeKey = a.bikes <= 0 ? "b0" : a.bikes == 1 ? "b1" : "bn"
        let slotKey = a.slots <= 0 ? "s0" : a.slots == 1 ? "s1" : "sn"
        return text("speech.status.\(bikeKey)\(slotKey)", a.stationName, a.bikes, a.slots)
    }

    /// Respuesta de un solo dato (bicis o huecos), con la misma lógica de frescura.
    private static func single(_ a: BiziAvailability, noun: String, live: () -> String) -> String {
        if a.isOffline { return text("speech.offlineOne", a.stationName, noun) }
        if a.isStale {
            if let age = a.ageMinutes {
                return text("speech.staleOne", a.stationName, noun, agoPhrase(minutes: age))
            }
            return text("speech.staleUnknownOne", a.stationName, noun)
        }
        return live()
    }

    private static func liveBikes(_ a: BiziAvailability) -> String {
        let key = a.bikes <= 0 ? "none" : a.bikes == 1 ? "one" : "many"
        return text("speech.bikes.\(key)", a.stationName, a.bikes)
    }

    private static func liveSlots(_ a: BiziAvailability) -> String {
        let key = a.slots <= 0 ? "none" : a.slots == 1 ? "one" : "many"
        return text("speech.slots.\(key)", a.stationName, a.slots)
    }

    private static func nearest(
        _ a: BiziAvailability,
        requiresBikes: Bool,
        requiresSlots: Bool,
        outsideRadius: Bool,
        radiusMeters: Int
    ) -> String {
        let kind = requiresBikes ? "bikes" : requiresSlots ? "slots" : "any"
        let distance = distancePhrase(a.distanceMeters)
        var sentence: String
        if outsideRadius {
            sentence = text(
                "speech.outside.\(kind)",
                lengthPhrase(radiusMeters), a.stationName, distance, bikesNoun(a.bikes), slotsNoun(a.slots)
            )
        } else {
            sentence = text("speech.nearest.\(kind)", a.stationName, distance, bikesNoun(a.bikes), slotsNoun(a.slots))
        }
        if a.isOffline {
            sentence += " " + text("speech.nearest.suffix.offline")
        } else if a.isStale, let age = a.ageMinutes {
            sentence += " " + text("speech.nearest.suffix.stale", agoPhrase(minutes: age))
        }
        return sentence
    }

    private static func favorites(count: Int, names: [String], onWatch: Bool) -> String {
        guard count > 0, !names.isEmpty else {
            return text(onWatch ? "speech.watch.favorites.none" : "speech.favorites.none")
        }
        let list = joined(names)
        if count == 1 { return text("speech.favorites.one", count, list) }
        if count <= names.count { return text("speech.favorites.many", count, list) }
        return text("speech.favorites.more", count, list)
    }
}
