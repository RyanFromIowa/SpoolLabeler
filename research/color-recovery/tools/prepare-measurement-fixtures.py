import argparse
import io
import struct
from pathlib import Path

from PIL import Image, ImageCms, ImageOps

parser = argparse.ArgumentParser(description="Prepare local-only sRGB pixel fixtures; photos are not bundled into the APK.")
parser.add_argument("directory", type=Path)
parser.add_argument("--output-directory", type=Path)
arguments = parser.parse_args()
sources = [arguments.directory] if arguments.directory.is_file() else sorted(arguments.directory.glob("PXL_*.jpg"))
for source in sources:
    with Image.open(source) as original:
        image = ImageOps.exif_transpose(original)
        profile = original.info.get("icc_profile")
        if profile:
            image = ImageCms.profileToProfile(image.convert("RGB"), ImageCms.ImageCmsProfile(io.BytesIO(profile)), ImageCms.createProfile("sRGB"), outputMode="RGB")
        else:
            image = image.convert("RGB")
        image.thumbnail((1600, 1600), Image.Resampling.LANCZOS)
        red, green, blue = image.split()
        alpha = Image.new("L", image.size, 255)
        pixels = Image.merge("RGBA", (alpha, red, green, blue)).tobytes()
        output = source.with_suffix(source.suffix + ".argb")
        if arguments.output_directory:
            arguments.output_directory.mkdir(parents=True, exist_ok=True)
            output = arguments.output_directory / output.name
        with output.open("wb") as stream:
            stream.write(struct.pack(">II", image.width, image.height))
            stream.write(pixels)
        print(f"{source.name}: {image.width} × {image.height} sRGB pixels")
