"""Estimate content motion near touch starts, without requiring gesture labels.

Usage: python touch_flow.py guide.mp4 [--screen WIDTH HEIGHT] > motion.csv
Reads an adjacent .csv. Older captures need --screen. Assumes portrait, full
size app content. Motion alone cannot distinguish a tap from an ignored input.
"""
import argparse
import csv
from pathlib import Path
import sys

import cv2 as cv
import numpy as np


# Threshold in the 360-wide analysis frame, applied across the observation window.
JITTER_PX = 8


def measure_motion(frames, x, y):
    if len(frames) < 2:
        return "unknown", 0, 0.0
    displacement = np.zeros(2)
    votes = np.zeros(4, dtype=int)
    for before, after in zip(frames, frames[1:]):
        # Follow nearby corners, including labels next to a blank touch area.
        mask = np.zeros_like(before)
        cv.ellipse(mask, (x, y), (140, 90), 0, 0, 360, 255, -1)
        pts = cv.goodFeaturesToTrack(before, 180, .008, 5, mask=mask)
        if pts is None:
            continue
        end, ok, err = cv.calcOpticalFlowPyrLK(before, after, pts, None)
        good = (ok.ravel() == 1) & (err.ravel() < 18)
        dx, dy = (end[good, 0] - pts[good, 0]).T
        moving = np.hypot(dx, dy) > .5
        if moving.sum() >= 4:
            displacement += np.median(np.column_stack((dx[moving],dy[moving])), axis=0)
        for i, (along, across) in enumerate(((-dx, dy), (dx, dy), (-dy, dx), (dy, dx))):
            votes[i] += np.count_nonzero(along > np.maximum(.5, 1.6 * abs(across)))
    if np.linalg.norm(displacement) <= JITTER_PX:
        return "no_clear_motion", votes.sum(), 0.0
    axis = votes.argmax()
    if votes[axis] < 18 or votes[axis] < .7 * votes.sum():
        return "uncertain" if votes.sum() >= 18 else "no_clear_motion", votes.sum(), 0.0
    return ("left", "right", "up", "down")[axis], votes.sum(), abs(float(displacement[axis//2]))


def motion(frames, x, y):
    return measure_motion(frames, x, y)[:2]


def analyze(movie, touches, screen=None, *, distance=False):
    cap = cv.VideoCapture(str(movie))
    if not cap.isOpened():
        raise ValueError(f"Cannot open {movie}")
    width = 360
    height = round(width * cap.get(cv.CAP_PROP_FRAME_HEIGHT) / cap.get(cv.CAP_PROP_FRAME_WIDTH))
    try:
        # One forward pass. Stop before the next contact and ignore autoplay
        # outside the short observation window following each touch.
        t = -1
        for i, row in enumerate(touches):
            w, h = screen or (int(row["screen_width"]), int(row["screen_height"]))
            start = int(row["ms"])
            stop = start + 300
            if i + 1 < len(touches):
                stop = min(stop, int(touches[i+1]["ms"]) - 35)
            frames = []
            due = start - 25
            while t < stop and cap.grab():
                t = cap.get(cv.CAP_PROP_POS_MSEC)
                if t < due or t > stop:
                    continue
                ok, image = cap.retrieve()
                if not ok:
                    break
                gray = cv.cvtColor(cv.resize(image, (width, height)), cv.COLOR_BGR2GRAY)
                frames.append(gray)
                due = t + 24
            x, y = int(row["x"]), int(row["y"])
            result = measure_motion(frames, round(x*width/w), round(y*height/h))
            yield (start, x, y) + (result if distance else result[:2])
    finally:
        cap.release()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("movie", type=Path)
    parser.add_argument("--screen", nargs=2, type=int)
    args = parser.parse_args()
    with args.movie.with_suffix(".csv").open() as f:
        rows = list(csv.DictReader(f))
    writer = csv.writer(sys.stdout)
    writer.writerow(["ms", "x", "y", "content_motion", "track_votes"])
    writer.writerows(analyze(args.movie, rows, args.screen))
