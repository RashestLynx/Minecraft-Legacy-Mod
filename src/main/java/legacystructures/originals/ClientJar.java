package legacystructures.originals;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/** Reads single files out of a client.jar on Mojang's download server without downloading all of it. */
final class ClientJar {
	private static final String URL = "https://piston-data.mojang.com/v1/objects/%s/client.jar";
	/** Files closer together than this are fetched in one request. */
	private static final int MAX_GAP = 32 * 1024;
	private static final int MAX_LOCAL_HEADER = 30 + 1024;

	private record Entry(String name, int method, long crc, int compressedSize, int size, int offset) {
		int end() {
			return offset + MAX_LOCAL_HEADER + compressedSize;
		}
	}

	private final HttpClient http;
	private final URI uri;
	private final int size;
	private Map<String, Entry> directory;

	ClientJar(HttpClient http, String sha1, int size) {
		this.http = http;
		this.uri = URI.create(URL.formatted(sha1));
		this.size = size;
	}

	/** The names of all files, for finding out what is in a folder. */
	Collection<String> names() throws IOException, InterruptedException {
		if (directory == null) directory = readDirectory();
		return directory.keySet();
	}

	Map<String, byte[]> read(Collection<String> names) throws IOException, InterruptedException {
		names();
		List<Entry> wanted = new ArrayList<>();
		for (String name : names) {
			Entry entry = directory.get(name);
			if (entry == null) throw new IOException(uri + " has no " + name);
			wanted.add(entry);
		}
		wanted.sort(Comparator.comparingInt(Entry::offset));
		Map<String, byte[]> files = new HashMap<>();
		for (int from = 0, to; from < wanted.size(); from = to) {
			int end = wanted.get(from).end();
			for (to = from + 1; to < wanted.size() && wanted.get(to).offset() <= end + MAX_GAP; to++) end = Math.max(end, wanted.get(to).end());
			int start = wanted.get(from).offset();
			ByteBuffer data = fetch(start, Math.min(end, size));
			for (Entry entry : wanted.subList(from, to)) files.put(entry.name(), extract(data, entry.offset() - start, entry));
		}
		return files;
	}

	private Map<String, Entry> readDirectory() throws IOException, InterruptedException {
		int tailStart = Math.max(0, size - 65557);
		ByteBuffer tail = fetch(tailStart, size);
		int end = tail.limit() - 22;
		while (end >= 0 && tail.getInt(end) != 0x06054b50) end--;
		if (end < 0) throw new IOException(uri + " is not a zip file");
		int directorySize = tail.getInt(end + 12), directoryStart = tail.getInt(end + 16);
		ByteBuffer directory = fetch(directoryStart, directoryStart + directorySize);
		Map<String, Entry> entries = new HashMap<>();
		for (int at = 0; at + 46 <= directory.limit() && directory.getInt(at) == 0x02014b50; ) {
			int nameLength = Short.toUnsignedInt(directory.getShort(at + 28));
			String name = new String(directory.array(), at + 46, nameLength, StandardCharsets.UTF_8);
			entries.put(name, new Entry(name, directory.getShort(at + 10), Integer.toUnsignedLong(directory.getInt(at + 16)),
					directory.getInt(at + 20), directory.getInt(at + 24), directory.getInt(at + 42)));
			at += 46 + nameLength + Short.toUnsignedInt(directory.getShort(at + 30)) + Short.toUnsignedInt(directory.getShort(at + 32));
		}
		return entries;
	}

	private byte[] extract(ByteBuffer data, int at, Entry entry) throws IOException {
		if (data.getInt(at) != 0x04034b50) throw new IOException("Damaged entry " + entry.name());
		int start = at + 30 + Short.toUnsignedInt(data.getShort(at + 26)) + Short.toUnsignedInt(data.getShort(at + 28));
		byte[] result = new byte[entry.size()];
		if (entry.method() == 0) {
			data.get(start, result);
		} else {
			Inflater inflater = new Inflater(true);
			try {
				inflater.setInput(data.array(), start, entry.compressedSize());
				int length = 0;
				while (length < result.length) {
					int read = inflater.inflate(result, length, result.length - length);
					if (read == 0) throw new IOException("Damaged entry " + entry.name());
					length += read;
				}
			} catch (DataFormatException e) {
				throw new IOException("Damaged entry " + entry.name(), e);
			} finally {
				inflater.end();
			}
		}
		CRC32 crc = new CRC32();
		crc.update(result);
		if (crc.getValue() != entry.crc()) throw new IOException("Wrong checksum for " + entry.name());
		return result;
	}

	private ByteBuffer fetch(int from, int to) throws IOException, InterruptedException {
		HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60))
				.header("Range", "bytes=" + from + "-" + (to - 1)).build();
		IOException failure = null;
		for (int attempt = 0; attempt < 3; attempt++) {
			try {
				HttpResponse<byte[]> response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
				byte[] body = response.body();
				if (response.statusCode() == 206 && body.length == to - from) return ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN);
				if (response.statusCode() == 200 && body.length == size) {
					// A proxy that does not support ranges sent the whole file.
					return ByteBuffer.wrap(Arrays.copyOfRange(body, from, to)).order(ByteOrder.LITTLE_ENDIAN);
				}
				failure = new IOException(uri + " answered " + response.statusCode() + " with " + body.length + " bytes");
			} catch (IOException e) {
				failure = e;
			}
		}
		throw failure;
	}
}
