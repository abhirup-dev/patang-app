"""Run only the Android detector. Usage: python nano.py best.pt screen.png ..."""
import hashlib
import json
import os
from pathlib import Path
import sys
from collections import Counter

os.environ["YOLO_OFFLINE"] = "true"
os.environ["TORCH_FORCE_WEIGHTS_ONLY_LOAD"] = "1"
import torch
from torch import nn
from ultralytics import YOLO
from ultralytics.nn.tasks import DetectionModel
from ultralytics.nn.modules import Conv, C2f, SPPF, DFL, Detect, Concat, Bottleneck

# https://huggingface.co/yasirfaizahmed/android_ui_detection_yolov8/resolve/main/best.pt
digest = "3f39b0d64832801072ac099ba370afe113aea32a360d4de8e24960b017b6d782"
weights = Path(sys.argv[1])
if hashlib.sha256(weights.read_bytes()).hexdigest() != digest:
    raise ValueError("Unexpected Android YOLO checkpoint")
with torch.serialization.safe_globals([
    DetectionModel, Conv, C2f, SPPF, DFL, Detect, Concat, Bottleneck,
    nn.BatchNorm2d, nn.MaxPool2d, nn.Conv2d, nn.Upsample, nn.SiLU,
    nn.Sequential, nn.ModuleList, set, torch.Size
]):
    model = YOLO(weights, task="detect")
torch.set_num_threads(4)
for filename in sys.argv[2:]:
    path = Path(filename)
    result = model.predict(path, device="cpu", imgsz=1280, conf=.30, verbose=False)[0]
    boxes = [dict(label=result.names[int(cls)], conf=round(score, 5), xyxy=coords)
             for *coords, score, cls in result.boxes.data.tolist()]
    boxes.sort(key=lambda b: (b["xyxy"][1], b["xyxy"][0]))
    path.with_suffix(".nano.json").write_text(json.dumps(
        dict(shape=result.orig_shape, speed=result.speed, boxes=boxes), indent=2))
    print(path, result.orig_shape, result.speed,
          Counter(b["label"] for b in boxes if b["conf"] >= .30))
