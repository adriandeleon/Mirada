// Writes a HEIC laid out as an iPhone lays out its photos, through libheif's encoder (the JDK's
// foreign function API): a grid of HEVC tiles whose last column and row are cut off (an iPhone's
// 4032 × 3024 is 8 × 6 tiles of 512, cropped), turned by an irot box as well as tagged with EXIF
// orientation 6, and with the colour profile on each tile rather than on the grid. For
// scripts/make-format-matrix.sh, since neither ImageMagick nor heif-enc here writes a grid.
//
// The picture, upright, is 48 × 32: red on the left half, blue on the right. Stored, it is that
// turned a quarter anticlockwise, 32 × 48 in 20-pixel tiles (2 × 3, cropped from 40 × 60), and
// irot turns it back: a reader that also applies the EXIF orientation turns it twice.
//
//   java --enable-native-access=ALL-UNNAMED scripts/WriteHeicGrid.java <profile.icc> <out.heic>
//
// Needs libheif 1.19 or later (libheif.so.1) with its x265 plugin.
// A JDK 25 compact source file (JEP 512): no build step, nothing outside java.base.

import static java.lang.foreign.ValueLayout.*;

static final int TILE = 20, COLUMNS = 2, ROWS = 3;
static final int WIDTH = 32, HEIGHT = 48; // stored; upright it is 48 × 32
static final int CHROMA_INTERLEAVED_RGB = 10, COLORSPACE_RGB = 1, CHANNEL_INTERLEAVED = 10;
static final int COMPRESSION_HEVC = 1;

/** struct heif_error { int code; int subcode; const char* message; }, returned by value. */
static final StructLayout ERROR = MemoryLayout.structLayout(
        JAVA_INT.withName("code"), JAVA_INT.withName("subcode"), ADDRESS.withName("message"));

static final Linker LINKER = Linker.nativeLinker();
static SymbolLookup heif;
static Arena arena;

static MethodHandle fn(String name, MemoryLayout result, MemoryLayout... args) {
    MemorySegment symbol = heif.find(name).orElseThrow(() -> new IllegalStateException("libheif has no " + name));
    return LINKER.downcallHandle(
            symbol, result == null ? FunctionDescriptor.ofVoid(args) : FunctionDescriptor.of(result, args));
}

/** Calls a libheif function that returns a heif_error, and stops on one. */
static void check(MethodHandle handle, Object... args) throws Throwable {
    Object[] withAllocator = new Object[args.length + 1];
    withAllocator[0] = arena; // a struct returned by value is written where this allocator says
    System.arraycopy(args, 0, withAllocator, 1, args.length);
    MemorySegment error = (MemorySegment) handle.invokeWithArguments(withAllocator);
    if (error.get(JAVA_INT, 0) != 0) {
        MemorySegment message = error.get(ADDRESS, ERROR.byteOffset(MemoryLayout.PathElement.groupElement("message")));
        System.err.println("libheif: " + message.reinterpret(Long.MAX_VALUE).getString(0));
        System.exit(1);
    }
}

static MethodHandle errorFn(String name, MemoryLayout... args) {
    return fn(name, ERROR, args);
}

void main(String[] args) throws Throwable {
    if (args.length != 2) {
        System.err.println("usage: java scripts/WriteHeicGrid.java <profile.icc> <out.heic>");
        System.exit(2);
    }
    Path profilePath = Path.of(args[0]);
    Path out = Path.of(args[1]);

    try (Arena a = Arena.ofConfined()) {
        arena = a;
        heif = SymbolLookup.libraryLookup("libheif.so.1", arena);
        MethodHandle contextAlloc = fn("heif_context_alloc", ADDRESS);
        MethodHandle encodingOptionsAlloc = fn("heif_encoding_options_alloc", ADDRESS);
        MethodHandle getPlane = fn("heif_image_get_plane", ADDRESS, ADDRESS, JAVA_INT, ADDRESS);
        MethodHandle getEncoder = errorFn("heif_context_get_encoder_for_format", ADDRESS, JAVA_INT, ADDRESS);
        MethodHandle setLossyQuality = errorFn("heif_encoder_set_lossy_quality", ADDRESS, JAVA_INT);
        MethodHandle addGridImage = errorFn(
                "heif_context_add_grid_image", ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS);
        MethodHandle imageCreate = errorFn("heif_image_create", JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS);
        MethodHandle addPlane = errorFn("heif_image_add_plane", ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT);
        MethodHandle setRawColorProfile =
                errorFn("heif_image_set_raw_color_profile", ADDRESS, ADDRESS, ADDRESS, JAVA_LONG);
        MethodHandle addImageTile =
                errorFn("heif_context_add_image_tile", ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, ADDRESS, ADDRESS);
        MethodHandle setPrimaryImage = errorFn("heif_context_set_primary_image", ADDRESS, ADDRESS);
        MethodHandle addExifMetadata = errorFn("heif_context_add_exif_metadata", ADDRESS, ADDRESS, ADDRESS, JAVA_INT);
        MethodHandle writeToFile = errorFn("heif_context_write_to_file", ADDRESS, ADDRESS);

        MemorySegment ctx = (MemorySegment) contextAlloc.invoke();
        MemorySegment encoderOut = arena.allocate(ADDRESS);
        check(getEncoder, ctx, COMPRESSION_HEVC, encoderOut);
        MemorySegment encoder = encoderOut.get(ADDRESS, 0);
        check(setLossyQuality, encoder, 90);
        byte[] profileBytes = Files.readAllBytes(profilePath);
        MemorySegment profile = arena.allocateFrom(JAVA_BYTE, profileBytes);

        // heif_encoding_options, version 5 on: image_orientation (an int enum) sits at byte 20 on a
        // 64-bit machine, after four bytes, a pointer and a byte. 6: "turn 90° clockwise to view",
        // as in EXIF.
        MemorySegment options = ((MemorySegment) encodingOptionsAlloc.invoke()).reinterpret(24);
        if (Byte.toUnsignedInt(options.get(JAVA_BYTE, 0)) < 5) {
            throw new IllegalStateException("libheif too old for image_orientation");
        }
        options.set(JAVA_INT, 20, 6);
        MemorySegment gridOut = arena.allocate(ADDRESS);
        check(addGridImage, ctx, WIDTH, HEIGHT, COLUMNS, ROWS, options, gridOut);
        MemorySegment grid = gridOut.get(ADDRESS, 0);
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                MemorySegment imageOut = arena.allocate(ADDRESS);
                check(imageCreate, TILE, TILE, COLORSPACE_RGB, CHROMA_INTERLEAVED_RGB, imageOut);
                MemorySegment image = imageOut.get(ADDRESS, 0);
                check(addPlane, image, CHANNEL_INTERLEAVED, TILE, TILE, 8);
                MemorySegment strideOut = arena.allocate(JAVA_INT);
                MemorySegment plane = (MemorySegment) getPlane.invoke(image, CHANNEL_INTERLEAVED, strideOut);
                int stride = strideOut.get(JAVA_INT, 0);
                plane = plane.reinterpret((long) stride * TILE);
                for (int y = 0; y < TILE; y++) {
                    for (int x = 0; x < TILE; x++) {
                        // Upright, red left and blue right; stored turned anticlockwise, so the
                        // upright picture's left half is the stored bottom half.
                        boolean red = (row * TILE + y) >= HEIGHT / 2;
                        int at = y * stride + 3 * x;
                        int[] rgb = red ? new int[] {0xD0, 0x30, 0x2A} : new int[] {0x2A, 0x5F, 0xD0};
                        for (int i = 0; i < 3; i++) plane.set(JAVA_BYTE, at + i, (byte) rgb[i]);
                    }
                }
                check(setRawColorProfile, image, arena.allocateFrom("prof"), profile, (long) profileBytes.length);
                check(addImageTile, ctx, grid, column, row, image, encoder);
            }
        }

        check(setPrimaryImage, ctx, grid);
        // EXIF orientation 6 (turn clockwise to view), big-endian, IFD0 with one entry.
        byte[] exifBytes = HexFormat.of().parseHex("4d4d002a00000008" + "0001" + "011200030000000100060000" + "00000000");
        MemorySegment exif = arena.allocateFrom(JAVA_BYTE, exifBytes);
        check(addExifMetadata, ctx, grid, exif, exifBytes.length);
        check(writeToFile, ctx, arena.allocateFrom(out.toString()));
    }
    String data = new String(Files.readAllBytes(out), StandardCharsets.ISO_8859_1);
    if (!data.contains("irot")) throw new IllegalStateException("libheif wrote no irot for the grid");
    if (!data.contains("grid")) throw new IllegalStateException("libheif wrote no grid");
}
