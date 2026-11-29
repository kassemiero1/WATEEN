"""Patch SideSign (SideStore's signing library) so apps that carry the
com.apple.developer.healthkit entitlement get the HealthKit feature
(legacy developer-services id HK421J6T7P) switched on for their App ID,
also on free accounts. SideStore then keeps HealthKit when it installs
or refreshes such an app, because the provisioning profile includes it."""
import pathlib, sys

p = pathlib.Path(sys.argv[1]) / "Sources/Models/Feature.swift"
s = p.read_text()

def edit(old, new):
    global s
    if s.count(old) != 1:
        sys.exit(f"anchor not found exactly once: {old!r}")
    s = s.replace(old, new)

edit("        case .appGroups:                       self = .appGroups\n",
     "        case .appGroups:                       self = .appGroups\n"
     "        case .healthKit:                       self = .healthKit\n")
edit('    static let appGroups: Feature                       = "APG3427HIY"\n',
     '    static let appGroups: Feature                       = "APG3427HIY"\n'
     '    static let healthKit: Feature                       = "HK421J6T7P"\n')
edit("    static let freeFeatures: Set<Feature> = [\n        .appGroups,\n",
     "    static let freeFeatures: Set<Feature> = [\n        .healthKit,\n        .appGroups,\n")
edit("    static let paidFeatures: Set<Feature> = [\n        .appGroups,\n",
     "    static let paidFeatures: Set<Feature> = [\n        .healthKit,\n        .appGroups,\n")
p.write_text(s)
print("SideSign patched")
