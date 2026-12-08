# Render test fixtures

The binary fixtures are intentionally small and checked in so connected tests do not depend on network access.

## Rotation metadata fixture

`rec709_1080p_rotate90.mp4` is the existing Rec.709 fixture copied without re-encoding and given a display matrix that Android reports as a 90° rotation:

```bash
ffmpeg -y -loglevel error \
  -display_rotation:v:0 -90 \
  -i rec709_1080p.mp4 -map 0 -c copy \
  rec709_1080p_rotate90.mp4

ffprobe -v error -select_streams v:0 \
  -show_entries stream=width,height:stream_side_data=rotation \
  -of default=nw=1 rec709_1080p_rotate90.mp4
```

The encoded axes remain 1920×1080; the display rotation is -90 in ffprobe and 90 through Android's `MediaMetadataRetriever`.

## Asymmetric orientation marker

`orientation_marker.mp4` has four quadrants: top-left red, top-right green, bottom-left blue, bottom-right yellow. Export tests use it to prove that a user 90° clockwise edit changes pixels in the intended direction rather than merely swapping dimensions.

```bash
ffmpeg -y -loglevel error \
  -f lavfi -i color=c=black:s=640x360:r=30:d=2 \
  -vf "drawbox=x=0:y=0:w=320:h=180:color=red:t=fill,\
drawbox=x=320:y=0:w=320:h=180:color=green:t=fill,\
drawbox=x=0:y=180:w=320:h=180:color=blue:t=fill,\
drawbox=x=320:y=180:w=320:h=180:color=yellow:t=fill" \
  -c:v libx264 -pix_fmt yuv420p -movflags +faststart \
  orientation_marker.mp4
```
