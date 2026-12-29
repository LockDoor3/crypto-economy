"""Require evidence of a complete, non-empty GameTest run, not just a zero exit."""
import argparse
from pathlib import Path
import re


def verified_count(text: str, minimum: int) -> int:
    if minimum < 1:
        raise ValueError("the required test floor must be positive")
    counts = re.findall(r"\bAll (\d+) required tests? passed\b", text)
    if len(counts) != 1:
        raise ValueError(f"expected exactly one successful test summary, got {len(counts)}")
    count = int(counts[0])
    if count < minimum:
        raise ValueError(f"expected at least {minimum} required tests, got {count}")
    return count


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("log", type=Path)
    parser.add_argument("minimum", type=int)
    args = parser.parse_args()
    count = verified_count(args.log.read_text(encoding="utf-8", errors="replace"), args.minimum)
    print(f"{count} required GameTests passed (floor {args.minimum}).")


if __name__ == "__main__":
    main()
