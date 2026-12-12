package cg.ins.cmmn.cheombu;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 첨부 파일 디스크 저장소
 * <pre>
 *  - 위치 = file.upload.dir / yyyyMM / UUID (확장자도 붙이지 않음 → 웹 서버가 실행·해석할 여지가 없다)
 *  - 사용자가 보낸 파일 이름은 경로에 절대 쓰지 않는다 (../ 같은 경로 조작 차단). 원래 이름은 DB에 표시용으로만
 *  - 상대 경로를 풀 때도 저장 폴더 밖이면 거부 (DB 값이 오염돼도 다른 파일을 내려주지 않게)
 *  - 저장하면서 SHA-256을 함께 계산 (한 번 읽기)
 * </pre>
 */
@Component("cheombuFileStore")
public class FileStore {

	private static final Logger LOG = LoggerFactory.getLogger(FileStore.class);
	private static final DateTimeFormatter YM = DateTimeFormatter.ofPattern("yyyyMM");

	private final Path base;

	public FileStore(@Value("${file.upload.dir}") String dir) {
		this.base = Paths.get(dir).toAbsolutePath().normalize();
	}

	/** 저장 결과 */
	public record Stored(String savePath, String hash, long size) {
	}

	public Stored save(InputStream in) throws IOException {
		String rel = YearMonth.now().format(YM) + "/" + UUID.randomUUID().toString().replace("-", "");
		Path target = resolve(rel);
		Files.createDirectories(target.getParent());
		MessageDigest md = sha256();
		long size;
		try (DigestInputStream din = new DigestInputStream(in, md)) {
			size = Files.copy(din, target);
		}
		return new Stored(rel, HexFormat.of().formatHex(md.digest()), size);
	}

	/** 상대 경로 → 실제 경로 (저장 폴더 밖이면 예외) */
	public Path resolve(String rel) {
		Path p = base.resolve(rel).normalize();
		if (!p.startsWith(base)) {
			throw new IllegalArgumentException("저장 폴더 밖의 경로: " + rel);
		}
		return p;
	}

	public String hash(Path p) throws IOException {
		MessageDigest md = sha256();
		try (InputStream in = new DigestInputStream(Files.newInputStream(p), md)) {
			in.transferTo(OutputStream.nullOutputStream());
		}
		return HexFormat.of().formatHex(md.digest());
	}

	/** 저장 취소 (DB 롤백 시). 실패해도 업무 오류로 만들지 않고 로그만 */
	public void deleteQuietly(String rel) {
		try {
			Files.deleteIfExists(resolve(rel));
		} catch (IOException | RuntimeException e) {
			LOG.warn("첨부 파일 정리 실패 (수동 정리 필요): {}", rel, e);
		}
	}

	private static MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new UncheckedIOException(new IOException(e));
		}
	}
}
