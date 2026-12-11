"""Netflix's official country Top 10s: keep only the newest week, as small JSON for NxS."""
import csv
import datetime
import json
import sys

src, out = sys.argv[1], sys.argv[2]
rows = list(csv.DictReader(open(src, encoding="utf-8"), delimiter="\t"))
latest = max(r["week"] for r in rows)
countries = {}
for r in rows:
    if r["week"] != latest:
        continue
    c = countries.setdefault(r["country_iso2"], {"movies": [], "shows": []})
    kind = "movies" if r["category"].lower().startswith("film") else "shows"
    c[kind].append({"rank": int(r["weekly_rank"]), "title": r["show_title"].strip(),
                    "season": (r.get("season_title") or "").strip() or None})
for c in countries.values():
    for kind in ("movies", "shows"):
        seen, items = set(), []
        for item in sorted(c[kind], key=lambda i: i["rank"]):
            # Two seasons of one show in the list: show it once, at its best rank.
            if item["title"].lower() in seen:
                continue
            seen.add(item["title"].lower())
            items.append(item)
        c[kind] = items
end = datetime.date.fromisoformat(latest)
data = {
    "source": "Netflix Top 10, netflix.com/tudum/top10",
    "week_start": (end - datetime.timedelta(days=6)).isoformat(),
    "week_end": latest,
    "countries": countries,
}
json.dump(data, open(out, "w", encoding="utf-8"), ensure_ascii=False)
us = countries.get("US", {})
print("Week", data["week_start"], "to", latest, "-", len(countries), "countries")
print("US movies:", [i["title"] for i in us.get("movies", [])])
print("US shows:", [i["title"] for i in us.get("shows", [])])
