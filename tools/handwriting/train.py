"""Trains the character classifier and exports it for the app.

usage: python train.py DATA.npz MODEL_OUT.bin TEST_VECTORS_OUT.bin [epochs]

The model is deliberately small (about 120k weights, ~240 KB as float16) so the app stays tiny
and can run it with a few plain loops (HandwritingNet.kt).
"""

import struct
import sys

import numpy as np
import torch
from torch import nn

from glyphs import CLASSES

MAGIC = b"BBHW"
VERSION = 1


class Net(nn.Module):
    def __init__(self, classes: int):
        super().__init__()
        self.conv1 = nn.Conv2d(1, 24, 3, padding=1)
        self.conv2 = nn.Conv2d(24, 48, 3, padding=1)
        self.conv3 = nn.Conv2d(48, 64, 3, padding=1)
        self.fc1 = nn.Linear(64 * 3 * 3, 128)
        self.fc2 = nn.Linear(128, classes)
        self.pool = nn.MaxPool2d(2)
        self.drop = nn.Dropout(0.3)

    def forward(self, x):
        x = self.pool(torch.relu(self.conv1(x)))
        x = self.pool(torch.relu(self.conv2(x)))
        x = self.pool(torch.relu(self.conv3(x)))
        x = torch.relu(self.fc1(x.flatten(1)))
        return self.fc2(self.drop(x))

    def tensors(self):
        return [
            self.conv1.weight,
            self.conv1.bias,
            self.conv2.weight,
            self.conv2.bias,
            self.conv3.weight,
            self.conv3.bias,
            self.fc1.weight,
            self.fc1.bias,
            self.fc2.weight,
            self.fc2.bias,
        ]


RNG = np.random.default_rng(0)


def shift(x: torch.Tensor) -> torch.Tensor:
    """On-the-fly jitter of up to one pixel, so every epoch sees slightly different images."""
    dx, dy = RNG.integers(-1, 2, 2)
    return torch.roll(x, shifts=(int(dy), int(dx)), dims=(2, 3))


def accuracy(model: Net, x: torch.Tensor, y: torch.Tensor) -> float:
    model.eval()
    with torch.no_grad():
        pred = torch.cat([model(x[i : i + 2048]).argmax(1) for i in range(0, len(x), 2048)])
    return (pred == y).float().mean().item()


def export(model: Net, path: str) -> None:
    labels = "".join(CLASSES).encode()
    with open(path, "wb") as f:
        f.write(MAGIC)
        f.write(struct.pack("<ii", VERSION, len(CLASSES)))
        f.write(struct.pack("<i", len(labels)))
        f.write(labels)
        for t in model.tensors():
            data = t.detach().numpy().astype("<f2").ravel()
            f.write(struct.pack("<i", data.size))
            f.write(data.tobytes())


def export_vectors(model: Net, x: torch.Tensor, path: str, count: int = 8) -> None:
    """Inputs and the logits of the *float16-rounded* model, for the Kotlin test."""
    rounded = Net(len(CLASSES))
    rounded.load_state_dict({k: v.half().float() for k, v in model.state_dict().items()})
    rounded.eval()
    with torch.no_grad():
        logits = rounded(x[:count])
    with open(path, "wb") as f:
        f.write(struct.pack("<ii", count, len(CLASSES)))
        f.write(x[:count].numpy().astype("<f4").tobytes())
        f.write(logits.numpy().astype("<f4").tobytes())


def main():
    data_path, model_out, vectors_out = sys.argv[1:4]
    epochs = int(sys.argv[4]) if len(sys.argv) > 4 else 14
    torch.manual_seed(0)
    d = np.load(data_path)

    def tensor(name):
        return torch.from_numpy(d[name]).unsqueeze(1)

    train_x, val_x, mnist_x = tensor("train_x"), tensor("val_x"), tensor("mnist_x")
    train_y = torch.from_numpy(d["train_y"].astype(np.int64))
    val_y = torch.from_numpy(d["val_y"].astype(np.int64))
    mnist_y = torch.from_numpy(d["mnist_y"].astype(np.int64))
    print(
        f"train {len(train_y)}  unseen-font val {len(val_y)} ({', '.join(d['val_fonts'])})  mnist test {len(mnist_y)}"
    )

    model = Net(len(CLASSES))
    optimizer = torch.optim.AdamW(model.parameters(), lr=3e-3, weight_decay=1e-4)
    steps = epochs * ((len(train_y) + 255) // 256)
    schedule = torch.optim.lr_scheduler.OneCycleLR(optimizer, max_lr=3e-3, total_steps=steps)
    loss_fn = nn.CrossEntropyLoss(label_smoothing=0.05)
    for epoch in range(epochs):
        model.train()
        order = torch.randperm(len(train_y))
        total = 0.0
        for i in range(0, len(order), 256):
            idx = order[i : i + 256]
            optimizer.zero_grad()
            loss = loss_fn(model(shift(train_x[idx])), train_y[idx])
            loss.backward()
            optimizer.step()
            schedule.step()
            total += loss.item() * len(idx)
        print(
            f"epoch {epoch + 1:2d}  loss {total / len(order):.3f}  "
            f"unseen fonts {accuracy(model, val_x, val_y):.3f}  mnist {accuracy(model, mnist_x, mnist_y):.3f}",
            flush=True,
        )

    model.eval()
    with torch.no_grad():
        pred = model(val_x).argmax(1)
    confusions: dict[str, int] = {}
    for p, t in zip(pred.tolist(), val_y.tolist(), strict=True):
        if p != t:
            key = f"{CLASSES[t]}->{CLASSES[p]}"
            confusions[key] = confusions.get(key, 0) + 1
    print("most confused (unseen fonts):", sorted(confusions.items(), key=lambda kv: -kv[1])[:15])
    export(model, model_out)
    export_vectors(model, val_x, vectors_out)
    print("exported", model_out, sum(t.numel() for t in model.tensors()), "weights")


if __name__ == "__main__":
    main()
