import os
import json
import urllib.request

base = os.environ.get("TOMATO_BASE_URL", "http://localhost:8080")

def post(path, body, headers=None):
    req = urllib.request.Request(base + path, data=json.dumps(body).encode(),
                                 headers={"Content-Type": "application/json", **(headers or {})},
                                 method="POST")
    with urllib.request.urlopen(req, timeout=10) as response:
        return json.load(response)

actors = post("/api/eval/actors", {
    "riders": 100, "restaurants": 2, "customers": 100,
    "near": {"lat": 23.2599, "lng": 77.4126}, "rider_capacity": 2
})
print(json.dumps({"riders": len(actors["riders"]), "restaurants": len(actors["restaurants"]),
                  "customers": len(actors["customers"])}))
