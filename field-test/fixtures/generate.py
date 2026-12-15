"""Generate synthetic geometry and GPX import fixtures for the Guangdong field test."""

import argparse
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET

ASSETS = Path(__file__).resolve().parents[1] / "src/main/assets"
SITES = {
    "shenzhen": ("深圳南山科技园", 22.5535, 113.9460),
    "guangzhou": ("广州越秀", 23.1305, 113.2624),
}
SHAPES = (
    ((-.008, -.010), (-.008, .010), (.008, .010), (.008, -.010), (-.008, -.010)),
    ((-.008, -.010), (.008, .010)),
    ((-.008, .010), (.008, -.010)),
)


def create_osm(path):
    osm = ET.Element("osm", version="0.6", generator="XCADEY field-test fixtures")
    ET.SubElement(osm, "bounds", minlat="22.544", minlon="113.251",
                  maxlat="23.140", maxlon="113.958")
    node_id = 1
    ways = []
    for title, latitude, longitude in SITES.values():
        for offsets in SHAPES:
            refs = []
            for dy, dx in offsets:
                ET.SubElement(osm, "node", id=str(node_id), version="1", timestamp="2026-01-01T00:00:00Z",
                              lat=f"{latitude + dy:.7f}", lon=f"{longitude + dx:.7f}")
                refs.append(str(node_id))
                node_id += 1
            ways.append((refs, title))
    for index, (refs, title) in enumerate(ways, 1):
        way = ET.SubElement(osm, "way", id=str(index), version="1", timestamp="2026-01-01T00:00:00Z")
        for ref in refs:
            ET.SubElement(way, "nd", ref=ref)
        ET.SubElement(way, "tag", k="highway", v="path")
        ET.SubElement(way, "tag", k="name", v=f"QA 路测 · {title}")
    ET.ElementTree(osm).write(path, encoding="UTF-8", xml_declaration=True)


def make_gpx(slug, title, latitude, longitude):
    gpx = ET.Element("gpx", version="1.1", creator="XCADEY field-test",
                     xmlns="http://www.topografix.com/GPX/1/1")
    track = ET.SubElement(gpx, "trk")
    ET.SubElement(track, "name").text = f"{title} · GPX 导入样例（非实骑路线）"
    segment = ET.SubElement(track, "trkseg")
    corners = ((-.0015, -.002), (-.0015, .002), (.0015, .002),
               (.0015, -.002), (-.0015, -.002))
    for start, end in zip(corners, corners[1:]):
        for step in range(24):
            t = step / 24
            lat = latitude + start[0] + (end[0] - start[0]) * t
            lon = longitude + start[1] + (end[1] - start[1]) * t
            point = ET.SubElement(segment, "trkpt", lat=f"{lat:.7f}", lon=f"{lon:.7f}")
            ET.SubElement(point, "ele").text = "18"
    ET.SubElement(segment, "trkpt", lat=f"{latitude - .0015:.7f}",
                  lon=f"{longitude - .002:.7f}")
    ET.ElementTree(gpx).write(ASSETS / f"{slug}.gpx", encoding="UTF-8", xml_declaration=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--osmosis", default="osmosis")
    args = parser.parse_args()
    ASSETS.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temp:
        source = Path(temp) / "guangdong.osm"
        create_osm(source)
        output = ASSETS / "guangdong-field-test.map"
        subprocess.run([args.osmosis, "--read-xml", f"file={source}",
                        "--mapfile-writer", f"file={output}", "type=ram",
                        "bbox=22.544,113.251,23.140,113.958",
                        "zoom-interval-conf=8,6,11,13,12,14,15,15,19"], check=True)
    for slug, (title, latitude, longitude) in SITES.items():
        make_gpx(slug, title, latitude, longitude)


if __name__ == "__main__":
    main()
