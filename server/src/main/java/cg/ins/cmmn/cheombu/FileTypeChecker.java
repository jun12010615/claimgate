package cg.ins.cmmn.cheombu;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

/**
 * 첨부 파일 종류 확인: 허용 확장자 + 파일 앞부분 바이트(매직 넘버)
 * <pre>
 *  - 확장자만 보면 "악성.exe"를 "진단서.pdf"로 이름만 바꿔 올릴 수 있다 → 실제 내용의 시작 바이트가 그 형식인지 확인
 *  - docx·xlsx·hwpx는 ZIP 기반(PK), hwp(5.0)는 OLE 복합 문서 형식
 *  - 이것만으로 악성 파일을 다 막지는 못한다 (운영에서는 백신 검사 연동 대상). 다운로드 응답은 항상 첨부(attachment)로만 내려
 *    브라우저가 바로 열거나 실행하지 않게 한다
 * </pre>
 */
public final class FileTypeChecker {

	private static final byte[] PDF  = {'%', 'P', 'D', 'F', '-'};
	private static final byte[] PNG  = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
	private static final byte[] JPG  = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
	private static final byte[] ZIP  = {'P', 'K', 0x03, 0x04};
	private static final byte[] OLE  = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1};

	/** 허용 확장자 → 시작 바이트 */
	private static final Map<String, byte[]> MAGIC = Map.of(
			"pdf", PDF,
			"png", PNG,
			"jpg", JPG,
			"jpeg", JPG,
			"docx", ZIP,
			"xlsx", ZIP,
			"hwpx", ZIP,
			"hwp", OLE);

	/** 확인에 필요한 앞부분 길이 */
	public static final int HEADER_LEN = 8;

	private FileTypeChecker() {
	}

	/** 화면 안내용 */
	public static String allowedText() {
		return "pdf, jpg, jpeg, png, hwp, hwpx, docx, xlsx";
	}

	/** 파일 이름의 확장자 (소문자, 없으면 빈 문자열) */
	public static String extension(String fileNm) {
		int dot = fileNm.lastIndexOf('.');
		return (dot < 0 || dot == fileNm.length() - 1) ? "" : fileNm.substring(dot + 1).toLowerCase(Locale.ROOT);
	}

	public static boolean isAllowed(String ext) {
		return MAGIC.containsKey(ext);
	}

	/** 앞부분 바이트가 그 확장자의 형식과 맞는지 */
	public static boolean matches(String ext, byte[] header) {
		byte[] magic = MAGIC.get(ext);
		return magic != null && header != null && header.length >= magic.length
				&& Arrays.equals(Arrays.copyOf(header, magic.length), magic);
	}
}
