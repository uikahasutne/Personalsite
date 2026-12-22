"""Convert one validated local WebP for the PNG/JPEG media API."""
import sys
from PIL import Image

with Image.open(sys.argv[1], formats=["WEBP"]) as image:
    if max(image.size) > 8192 or image.width * image.height > 20_000_000:
        raise ValueError("Image too large")
    if image.is_animated:
        raise ValueError("Animated WebP is unsupported")
    image.save(sys.stdout.buffer, "PNG")
