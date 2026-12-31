#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BUILD_DIR="$ROOT_DIR/third_party/tinyasr"
JNILIBS_DIR="$ROOT_DIR/app/src/main/jniLibs"

if ! command -v cargo >/dev/null 2>&1; then
  echo "Error: Rust/Cargo not found. Install from https://rustup.rs" >&2
  exit 1
fi

if ! command -v cargo-ndk >/dev/null 2>&1; then
  echo "Installing cargo-ndk..."
  cargo install cargo-ndk
fi

rustup target add aarch64-linux-android armv7-linux-androideabi

if [ ! -d "$BUILD_DIR" ]; then
  mkdir -p "$(dirname "$BUILD_DIR")"
  git clone --depth 1 https://github.com/dkaraush/tinyasr.git "$BUILD_DIR"
else
  git -C "$BUILD_DIR" pull --ff-only
fi

cd "$BUILD_DIR"
cargo ndk -t arm64-v8a -t armeabi-v7a --platform 26 build --release --features c-api

mkdir -p "$JNILIBS_DIR/arm64-v8a" "$JNILIBS_DIR/armeabi-v7a"
cp target/aarch64-linux-android/release/libtinyasr.a "$JNILIBS_DIR/arm64-v8a/libtinyasr.a"
cp target/armv7-linux-androideabi/release/libtinyasr.a "$JNILIBS_DIR/armeabi-v7a/libtinyasr.a"
cp include/tinyasr.h "$ROOT_DIR/app/src/main/cpp/include/tinyasr.h"

echo "Done! libtinyasr.a copied to app/src/main/jniLibs/{arm64-v8a,armeabi-v7a}"
