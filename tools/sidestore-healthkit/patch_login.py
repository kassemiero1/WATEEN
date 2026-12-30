"""Finish the fix for Apple's sign-in error -20970 in SideSign (SideStore's signing library).

Since 25 December 2026 Apple refuses a sign-in request that does not name the app. SideSign's
open pull request 14 (merged by the workflow before this runs) names it on the sign-in requests,
the way iLoader 2.4.8 does. iLoader also names it on the verification-code requests, so this
adds the same two headers there."""
import pathlib, sys

p = pathlib.Path(sys.argv[1]) / "Sources/DeveloperPortal/Authentication.swift"
s = p.read_text()
for needed in ('"capp": customHeaders.grandSlam.clientAppName', '"X-Apple-I-Client-Bundle-Id": h.grandSlam.clientBundleID'):
    if s.count(needed) != 1:
        sys.exit(f"pull request 14 is not in place: {needed!r}")
old = ('            "User-Agent": h.developerServices.userAgent,\n'
       '            "X-Apple-App-Info": h.grandSlam.authApp,\n'
       '            "X-Xcode-Version": context.xcodeVersion,\n')
if s.count(old) != 1:
    sys.exit("verification-code request not found exactly once")
s = s.replace(old, old +
    '            "X-Apple-Client-App-Name": h.grandSlam.clientAppName,\n'
    '            "X-Apple-I-Client-Bundle-Id": h.grandSlam.clientBundleID,\n')
p.write_text(s)
print("SideSign sign-in patched")
