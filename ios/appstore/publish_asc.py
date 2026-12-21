#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.11"
# dependencies = ["PyJWT[crypto]>=2.10,<3"]
# ///
"""Publish Three News after creating its App Store Connect app record."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import plistlib
import re
import struct
import subprocess
import sys
import time
from urllib.error import HTTPError
from urllib.parse import urlencode, urljoin
from urllib.request import Request, urlopen
from zipfile import ZipFile

import jwt

BUNDLE_ID = "com.tbse.threenews"
TEAM_ID = "CTKW36F3GP"
LOCALE = "en-US"
BASE = "https://api.appstoreconnect.apple.com"
ROOT = Path(__file__).resolve().parent
APP_FORM = "https://appstoreconnect.apple.com/apps"
MANUAL_PRIVACY = (
    "In App Store Connect, open App Privacy and publish the Analytics disclosures in metadata.md."
)
DISPLAY_SIZES = {
    "iphone": ("APP_IPHONE_67", {(1320, 2868), (1290, 2796)}, 3),
    "ipad": ("APP_IPAD_PRO_3GEN_129", {(2064, 2752), (2048, 2732)}, 2),
}


class ASCError(RuntimeError):
    def __init__(self, method, path, status, body):
        self.status = status
        super().__init__(f"{method} {path}: HTTP {status} {body}")


class ASC:
    def __init__(self):
        self.key_id = os.environ["ASC_KEY_ID"]
        self.issuer = os.environ["ASC_ISSUER_ID"]
        self.key_dir = Path(os.environ.get("API_PRIVATE_KEYS_DIR", "~/.appstoreconnect/private_keys")).expanduser()
        self.key = (self.key_dir / f"AuthKey_{self.key_id}.p8").read_bytes()

    def call(self, method, path, body=None):
        now = int(time.time())
        token = jwt.encode(
            {"iss": self.issuer, "iat": now, "exp": now + 900, "aud": "appstoreconnect-v1"},
            self.key, algorithm="ES256", headers={"kid": self.key_id},
        )
        url = urljoin(BASE, path)
        if not url.startswith(BASE + "/"):
            raise ValueError("Unexpected App Store Connect API host")
        request = Request(url, data=json.dumps(body).encode() if body is not None else None,
                          headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"},
                          method=method)
        try:
            with urlopen(request, timeout=90) as response:
                payload = response.read()
                return json.loads(payload) if payload else {}
        except HTTPError as error:
            raise ASCError(method, path.split("?")[0], error.code, error.read().decode()[:2000]) from None

    def pages(self, path, options=None, **filters):
        query = {"limit": 200, **(options or {}), **{f"filter[{key}]": value for key, value in filters.items()}}
        next_path = f"{path}?{urlencode(query)}"
        while next_path:
            response = self.call("GET", next_path)
            yield response
            next_path = response.get("links", {}).get("next")

    def all(self, path, options=None, **filters):
        for page in self.pages(path, options, **filters):
            yield from page["data"]

    def read(self, path):
        try:
            return self.call("GET", path)["data"]
        except ASCError as error:
            if error.status == 404:
                return None
            raise

    def save(self, kind, item=None, attributes=None, relationships=None, included=None, api_version=1):
        data = {"type": kind}
        if attributes is not None:
            data["attributes"] = attributes
        if relationships is not None:
            data["relationships"] = relationships
        path = f"/v{api_version}/{kind}"
        if item:
            data["id"] = item["id"]
            path += "/" + item["id"]
        body = {"data": data}
        if included is not None:
            body["included"] = included
        return self.call("PATCH" if item else "POST", path, body)["data"]

    def upload_build(self, ipa):
        subprocess.run(
            ["xcrun", "altool", "--upload-app", "-f", str(ipa), "--apiKey", self.key_id, "--apiIssuer", self.issuer],
            check=True, env={**os.environ, "API_PRIVATE_KEYS_DIR": str(self.key_dir)},
        )


def ref(kind, identifier):
    return {"type": kind, "id": identifier}


def link(kind, identifier):
    return {"data": ref(kind, identifier)}


def match(items, field, value):
    return next((item for item in items if item["attributes"].get(field) == value), None)


def localized(api, path, kind, attributes, relationship, parent_kind, parent_id):
    current = match(api.all(path), "locale", LOCALE)
    if current:
        return api.save(kind, current, attributes)
    return api.save(kind, attributes={"locale": LOCALE, **attributes},
                    relationships={relationship: link(parent_kind, parent_id)})


def metadata():
    sections = re.split(r"^## (.+)$", (ROOT / "metadata.md").read_text(), flags=re.MULTILINE)
    values = {key: text.strip() for key, text in zip(sections[1::2], sections[2::2])}
    for key, limit in {"App Name": 30, "Subtitle": 30, "Promotional Text": 170, "Keywords": 100}.items():
        length = len(values[key].encode()) if key == "Keywords" else len(values[key])
        if not 0 < length <= limit:
            raise ValueError(f"{key} must have 1–{limit} characters (bytes for keywords)")
    return values


def screenshot_paths():
    groups = {}
    for prefix, (display_type, allowed, minimum) in DISPLAY_SIZES.items():
        files = sorted((ROOT / "screenshots").glob(f"{prefix}-*.png"))
        if not minimum <= len(files) <= 10:
            raise ValueError(f"Expected {minimum}–10 {prefix} screenshots, found {len(files)}")
        for path in files:
            with path.open("rb") as stream:
                header = stream.read(26)
            if header[:8] != b"\x89PNG\r\n\x1a\n":
                raise ValueError(f"{path.name} must be PNG")
            width, height, depth, color = struct.unpack(">IIBB", header[16:])
            if (min(width, height), max(width, height)) not in allowed or (depth, color) != (8, 2):
                raise ValueError(f"{path.name} must be 8-bit opaque RGB at an accepted App Store size")
        groups[display_type] = files
    return groups


def ipa_identity(ipa):
    with ZipFile(ipa) as archive:
        info = plistlib.loads(archive.read("Payload/ThreeNews.app/Info.plist"))
        config_path = "Payload/ThreeNews.app/GoogleService-Info.plist"
        if config_path not in archive.namelist():
            raise ValueError("The release IPA is missing GoogleService-Info.plist. See the release instructions.")
        config = plistlib.loads(archive.read(config_path))
        if config.get("BUNDLE_ID") != BUNDLE_ID or not config.get("GOOGLE_APP_ID"):
            raise ValueError("The IPA contains an invalid Firebase configuration")
    if info["CFBundleIdentifier"] != BUNDLE_ID:
        raise ValueError(f"{ipa} has an unexpected bundle ID")
    if info.get("ITSAppUsesNonExemptEncryption") is not False:
        raise ValueError("The IPA must declare no non-exempt encryption")
    return info["CFBundleShortVersionString"], info["CFBundleVersion"]


def setup_price_and_availability(api, app):
    app_path = f"/v1/apps/{app}"
    schedule = api.read(f"{app_path}/appPriceSchedule")
    manual_prices = []
    if schedule is not None:
        try:
            manual_prices = list(api.pages(
                f"/v1/appPriceSchedules/{schedule['id']}/manualPrices", {"include": "appPricePoint"},
            ))
        except ASCError as error:  # a new app can have a schedule stub with no prices yet
            if error.status != 404:
                raise
    if not any(page["data"] for page in manual_prices):
        points = api.all(f"{app_path}/appPricePoints", territory="USA")
        free = next((point for point in points if float(point["attributes"]["customerPrice"]) == 0), None)
        if free is None:
            raise RuntimeError("Apple did not return a free USA price point")
        price = ref("appPrices", "${free-price}") | {
            "relationships": {"appPricePoint": link("appPricePoints", free["id"])}
        }
        api.save("appPriceSchedules", relationships={
            "app": link("apps", app), "baseTerritory": link("territories", "USA"),
            "manualPrices": {"data": [ref(price["type"], price["id"])]},
        }, included=[price])
    else:
        for page in manual_prices:
            points = {item["id"]: item for item in page.get("included", []) if item["type"] == "appPricePoints"}
            for manual in page["data"]:
                point_id = manual["relationships"]["appPricePoint"]["data"]["id"]
                if point_id not in points or float(points[point_id]["attributes"]["customerPrice"]) != 0:
                    raise RuntimeError("Confirm the existing price schedule is Free in Pricing and Availability")

    availability = api.read(f"{app_path}/appAvailabilityV2")
    if availability is None:
        territories = [
            ref("territoryAvailabilities", "${" + territory["id"] + "}") | {
                "attributes": {"available": True, "preOrderEnabled": False},
                "relationships": {"territory": link("territories", territory["id"])},
            } for territory in api.all("/v1/territories")
        ]
        api.save("appAvailabilities", attributes={"availableInNewTerritories": True}, relationships={
            "app": link("apps", app),
            "territoryAvailabilities": {"data": [ref(item["type"], item["id"]) for item in territories]},
        }, included=territories, api_version=2)


def setup_app_info(api, app, values):
    api.save("apps", ref("apps", app), {"contentRightsDeclaration": "USES_THIRD_PARTY_CONTENT"})
    infos = list(api.all(f"/v1/apps/{app}/appInfos"))
    info = next((item for item in infos if item["attributes"].get("appStoreState") == "PREPARE_FOR_SUBMISSION"),
                infos[0] if len(infos) == 1 else None)
    if info is None:
        raise RuntimeError("Could not select the editable app information record")
    api.save("appInfos", info, relationships={"primaryCategory": link("appCategories", "NEWS")})
    info_id = info["id"]
    localized(api, f"/v1/appInfos/{info_id}/appInfoLocalizations", "appInfoLocalizations", {
        "name": values["App Name"], "subtitle": values["Subtitle"], "privacyPolicyUrl": values["Privacy Policy URL"],
    }, "appInfo", "appInfos", info_id)

    rating = api.read(f"/v1/appInfos/{info_id}/ageRatingDeclaration")
    if rating is None:
        raise RuntimeError("App Store Connect did not return an age-rating questionnaire")
    absent = [
        "advertising", "datingAndRelationships", "gambling", "lootBox", "messagingAndChat",
        "parentalControls", "ageAssurance", "sharedLocation", "socialMedia", "socialMediaAgeRestricted",
        "unrestrictedWebAccess", "userGeneratedContent",
    ]
    frequencies = [
        "alcoholTobaccoOrDrugUseOrReferences", "contests", "gamblingSimulated", "medicalOrTreatmentInformation",
        "profanityOrCrudeHumor", "sexualContentGraphicAndNudity", "sexualContentOrNudity", "horrorOrFearThemes",
        "violenceCartoonOrFantasy", "violenceRealisticProlongedGraphicOrSadistic",
    ]
    api.save("ageRatingDeclarations", rating, {
        **dict.fromkeys(absent, False), **dict.fromkeys(frequencies, "NONE"),
        "healthOrWellnessTopics": False, "gunsOrOtherWeapons": "INFREQUENT_OR_MILD",
        "violenceRealistic": "INFREQUENT_OR_MILD", "matureOrSuggestiveThemes": "INFREQUENT_OR_MILD",
        "ageRatingOverrideV2": "NONE",
    })


def processing_build(api, app, version, number):
    builds = api.all("/v1/builds", app=app, version=number, **{"preReleaseVersion.version": version})
    return next(builds, None)


def wait_for_build(api, app, version, number, ipa):
    if processing_build(api, app, version, number) is None:
        api.upload_build(ipa)
    deadline = time.monotonic() + 45 * 60
    while time.monotonic() < deadline:
        build = processing_build(api, app, version, number)
        if build:
            state = build["attributes"]["processingState"]
            if state == "VALID":
                return build
            if state in {"FAILED", "INVALID"}:
                raise RuntimeError(f"Build {version} ({number}) is {state}")
        print(f"Waiting for Apple to process {version} ({number})", flush=True)
        time.sleep(30)
    raise RuntimeError("Build processing timed out. Rerun after the build appears in App Store Connect.")


def setup_testflight(api, app, build, values, tester_email):
    bid = build["id"]
    localized(api, f"/v1/builds/{bid}/betaBuildLocalizations", "betaBuildLocalizations",
              {"whatsNew": values["Beta Testing Notes"]}, "build", "builds", bid)
    groups = [group for group in api.all(f"/v1/apps/{app}/betaGroups")
              if group["attributes"]["isInternalGroup"]]
    if not groups:
        groups = [api.save("betaGroups", attributes={"name": "Internal Testing", "isInternalGroup": True},
                           relationships={"app": link("apps", app)})]
    for group in groups:
        path = f"/v1/betaGroups/{group['id']}"
        if not group["attributes"].get("hasAccessToAllBuilds"):
            already_added = any(item["id"] == bid for item in api.all(f"{path}/builds"))
            if not already_added:
                api.call("POST", f"{path}/relationships/builds", {"data": [ref("builds", bid)]})
        if tester_email:
            team_member = next(api.all("/v1/users", username=tester_email), None)
            tester = next(api.all("/v1/betaTesters", email=tester_email), None) if team_member else None
            if tester is None:
                print(f"Add {tester_email} as an internal tester in TestFlight for {group['attributes']['name']}.")
            elif not any(item["id"] == tester["id"] for item in api.all(f"{path}/betaTesters")):
                api.call("POST", f"{path}/relationships/betaTesters", {"data": [ref("betaTesters", tester["id"])]})
    print(f"TestFlight build assigned to {len(groups)} internal group(s).")


def setup_screenshots(api, locale_id, groups):
    sets = list(api.all(f"/v1/appStoreVersionLocalizations/{locale_id}/appScreenshotSets"))
    screenshot_ids = []
    for display_type, files in groups.items():
        screenshot_set = match(sets, "screenshotDisplayType", display_type)
        if screenshot_set is None:
            screenshot_set = api.save("appScreenshotSets", attributes={"screenshotDisplayType": display_type},
                                       relationships={"appStoreVersionLocalization": link("appStoreVersionLocalizations", locale_id)})
        set_id = screenshot_set["id"]
        existing = list(api.all(f"/v1/appScreenshotSets/{set_id}/appScreenshots"))
        ordered = []
        for file in files:
            content = file.read_bytes()
            digest = hashlib.md5(content, usedforsecurity=False).hexdigest()
            shot = match(existing, "fileName", file.name)
            if shot and (shot["attributes"].get("sourceFileChecksum") != digest
                         or shot["attributes"].get("assetDeliveryState", {}).get("state") == "FAILED"):
                api.call("DELETE", f"/v1/appScreenshots/{shot['id']}")
                shot = None
            if shot is None:
                shot = api.save("appScreenshots", attributes={"fileName": file.name, "fileSize": len(content)},
                                relationships={"appScreenshotSet": link("appScreenshotSets", set_id)})
                for operation in shot["attributes"]["uploadOperations"]:
                    offset = operation["offset"]
                    headers = {item["name"]: item["value"] for item in operation["requestHeaders"]}
                    upload = Request(operation["url"], data=content[offset:offset + operation["length"]],
                                     headers=headers, method=operation["method"])
                    with urlopen(upload, timeout=90):
                        pass
                api.save("appScreenshots", shot, {"uploaded": True, "sourceFileChecksum": digest})
            ordered.append(ref("appScreenshots", shot["id"]))
        ours = {item["id"] for item in ordered}
        ordered.extend(ref("appScreenshots", item["id"]) for item in existing
                       if item["id"] not in ours and item["attributes"]["fileName"] not in {p.name for p in files})
        api.call("PATCH", f"/v1/appScreenshotSets/{set_id}/relationships/appScreenshots", {"data": ordered})
        screenshot_ids.extend(item["id"] for item in ordered)
    deadline = time.monotonic() + 600
    pending = set(screenshot_ids)
    while pending and time.monotonic() < deadline:
        for identifier in sorted(pending):
            shot = api.read(f"/v1/appScreenshots/{identifier}")
            delivery = shot["attributes"]["assetDeliveryState"]
            if delivery["state"] == "COMPLETE":
                pending.remove(identifier)
            elif delivery["state"] == "FAILED":
                raise RuntimeError(f"Screenshot {shot['attributes']['fileName']} failed: {delivery.get('errors')}")
        if pending:
            time.sleep(10)
    if pending:
        raise RuntimeError("Apple is still processing screenshots. Rerun once they finish.")


def store_version(api, app, version, build, values, phone):
    current = match(api.all(f"/v1/apps/{app}/appStoreVersions", platform="IOS"), "versionString", version)
    review_attributes = {"copyright": "2026 Todd Smith", "releaseType": "MANUAL", "usesIdfa": False}
    if current is None:
        current = api.save("appStoreVersions", attributes={
            **review_attributes, "platform": "IOS", "versionString": version,
        }, relationships={"app": link("apps", app)})
    else:
        api.save("appStoreVersions", current, review_attributes)
    vid = current["id"]
    api.call("PATCH", f"/v1/appStoreVersions/{vid}/relationships/build", link("builds", build["id"]))
    locale = localized(api, f"/v1/appStoreVersions/{vid}/appStoreVersionLocalizations", "appStoreVersionLocalizations", {
        "description": values["Description"], "keywords": values["Keywords"],
        "promotionalText": values["Promotional Text"], "supportUrl": values["Support URL"],
    }, "appStoreVersion", "appStoreVersions", vid)
    # The initial version has no What's New field. The copy is in metadata.md for reference.
    detail = api.read(f"/v1/appStoreVersions/{vid}/appStoreReviewDetail")
    review = {"contactFirstName": "Todd", "contactLastName": "Smith", "contactEmail": values["Contact Email"],
              "demoAccountRequired": False, "notes": values["Review Notes"]}
    if phone:
        review["contactPhone"] = phone
    api.save("appStoreReviewDetails", detail, review,
             None if detail else {"appStoreVersion": link("appStoreVersions", vid)})
    return vid, locale["id"]


def submit(api, app, version_id):
    drafts = api.all("/v1/reviewSubmissions", app=app, platform="IOS", state="READY_FOR_REVIEW")
    draft = next(drafts, None)
    if draft is None:
        draft = api.save("reviewSubmissions", attributes={"platform": "IOS"},
                         relationships={"app": link("apps", app)})
    sid = draft["id"]
    items = list(api.all(f"/v1/reviewSubmissions/{sid}/items", {"include": "appStoreVersion"}))
    if not any(item.get("relationships", {}).get("appStoreVersion", {}).get("data", {}).get("id") == version_id
               for item in items):
        if items:
            raise RuntimeError("Review draft already contains other items. Check the draft in App Store Connect.")
        api.save("reviewSubmissionItems", relationships={
            "reviewSubmission": link("reviewSubmissions", sid), "appStoreVersion": link("appStoreVersions", version_id),
        })
    api.save("reviewSubmissions", draft, {"submitted": True})
    print("Submitted to App Review. Release is set to manual.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ipa", type=Path, default=ROOT.parent / "build/export/ThreeNews.ipa")
    parser.add_argument("--review-phone", default=os.environ.get("ASC_REVIEW_PHONE"))
    parser.add_argument("--internal-tester", help="Existing TestFlight internal tester email")
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--check", action="store_true", help="Check credentials and record status only")
    modes.add_argument("--verify-local", action="store_true", help="Check local listing, screenshots and IPA only")
    modes.add_argument("--prepare-only", action="store_true", help="Upload and prepare the listing without submitting")
    args = parser.parse_args()

    if args.verify_local:
        metadata()
        screenshot_paths()
        version, number = ipa_identity(args.ipa)
        print(f"Local metadata, screenshots and IPA checked for {BUNDLE_ID} {version} ({number}).")
        return

    api = ASC()
    bundle = next(api.all("/v1/bundleIds", identifier=BUNDLE_ID), None)
    if not bundle or bundle["attributes"].get("seedId") != TEAM_ID:
        raise RuntimeError(f"Bundle ID {BUNDLE_ID} is missing for team {TEAM_ID}")
    print(f"Bundle ID registered with team {TEAM_ID} ({bundle['id']}).", flush=True)
    record = next(api.all("/v1/apps", bundleId=BUNDLE_ID), None)
    if record is None:
        raise RuntimeError(f"No app record. Create it at {APP_FORM} using Apps → + → New App.")
    app = record["id"]
    print(f"App record: {APP_FORM}/{app}.", flush=True)
    if args.check:
        return

    values = metadata()
    groups = screenshot_paths()
    version, number = ipa_identity(args.ipa)
    build = wait_for_build(api, app, version, number, args.ipa)
    if build["attributes"].get("usesNonExemptEncryption") is not False:
        api.save("builds", build, {"usesNonExemptEncryption": False})
    setup_testflight(api, app, build, values, args.internal_tester)
    current = match(api.all(f"/v1/apps/{app}/appStoreVersions", platform="IOS"), "versionString", version)
    if current and current["attributes"].get("appStoreState") not in {
        "PREPARE_FOR_SUBMISSION", "DEVELOPER_REJECTED", "REJECTED", "METADATA_REJECTED", "INVALID_BINARY",
        "READY_FOR_REVIEW",
    }:
        print(f"App Store version already has state {current['attributes']['appStoreState']}.")
        return
    if current and current["attributes"].get("appStoreState") == "READY_FOR_REVIEW":
        vid = current["id"]
    else:
        setup_app_info(api, app, values)
        setup_price_and_availability(api, app)
        vid, locale = store_version(api, app, version, build, values, args.review_phone)
        setup_screenshots(api, locale, groups)
    print(MANUAL_PRIVACY, flush=True)
    if not args.prepare_only:
        submit(api, app, vid)


if __name__ == "__main__":
    try:
        main()
    except (RuntimeError, ValueError, KeyError, OSError, subprocess.CalledProcessError) as error:
        sys.exit(str(error))
