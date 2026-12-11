package cg.cmmn.login.service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import cg.cmmn.exception.BizException;

/**
 * <pre>
 * @title   비밀번호 정책 + 임시 비밀번호 생성
 * @desc    DB를 쓰지 않는 순수 로직 → 단위 테스트로 규칙을 하나씩 검증한다.
 * </pre>
 *
 * 정책
 * <ul>
 *   <li>8~20자 (BCrypt는 72바이트까지만 비교하므로 상한을 둔다)</li>
 *   <li>영문·숫자·특수문자를 각각 1자 이상</li>
 *   <li>공백 불가, 사번 포함 불가, 같은 문자 3번 이상 연속 불가 (aaa, 111)</li>
 * </ul>
 * "현재 비밀번호와 같으면 안 됨"은 해시 비교가 필요해서 서비스에서 확인한다.
 *
 * @since   2026. 12. 12.
 * =================== 변경 내역 ==================
 * 날짜              변경자      내용
 * ------------------------------------------------
 * 2026. 12. 12.     강준일      최초작성
 */
public final class PasswordPolicy {

	public static final int MIN_LEN = 8;
	public static final int MAX_LEN = 20;

	/** 화면 안내문 (클라이언트 팝업과 같은 문장) */
	public static final String GUIDE = "8~20자, 영문·숫자·특수문자를 각각 1자 이상 포함 (사번 포함 불가)";

	/** 임시 비밀번호 문자 (헷갈리는 0/O, 1/l/I 제외) */
	private static final String UPPER   = "ABCDEFGHJKLMNPQRSTUVWXYZ";
	private static final String LOWER   = "abcdefghijkmnpqrstuvwxyz";
	private static final String DIGIT   = "23456789";
	private static final String SPECIAL = "!@#$%^*";
	private static final int    TEMP_LEN = 12;

	private static final SecureRandom RANDOM = new SecureRandom();

	private PasswordPolicy() {
	}

	/**
	 * 정책 검사. 어긋나면 사용자에게 보여 줄 문장으로 BizException.
	 */
	public static void validate(String userNo, String pw) {
		if (pw == null || pw.isEmpty()) {
			throw new BizException("새 비밀번호 은(는) 필수입력항목입니다.");
		}
		if (pw.length() < MIN_LEN || pw.length() > MAX_LEN) {
			throw new BizException("비밀번호는 " + MIN_LEN + "~" + MAX_LEN + "자로 입력하세요.");
		}
		boolean letter = false, digit = false, special = false;
		for (int i = 0; i < pw.length(); i++) {
			char c = pw.charAt(i);
			if (Character.isWhitespace(c)) {
				throw new BizException("비밀번호에 공백을 넣을 수 없습니다.");
			}
			if (c > 0x7E) {
				throw new BizException("비밀번호는 영문·숫자·특수문자만 사용할 수 있습니다.");
			}
			if (Character.isLetter(c)) {
				letter = true;
			} else if (Character.isDigit(c)) {
				digit = true;
			} else {
				special = true;
			}
		}
		if (!(letter && digit && special)) {
			throw new BizException("비밀번호는 영문·숫자·특수문자를 각각 1자 이상 포함해야 합니다.");
		}
		if (userNo != null && !userNo.isBlank()
				&& pw.toUpperCase(Locale.ROOT).contains(userNo.trim().toUpperCase(Locale.ROOT))) {
			throw new BizException("비밀번호에 사번을 넣을 수 없습니다.");
		}
		for (int i = 2; i < pw.length(); i++) {
			if (pw.charAt(i) == pw.charAt(i - 1) && pw.charAt(i) == pw.charAt(i - 2)) {
				throw new BizException("같은 문자를 3번 이상 연속으로 쓸 수 없습니다.");
			}
		}
	}

	/**
	 * 임시 비밀번호 (12자, 대문자·소문자·숫자·특수문자 각 1자 이상, SecureRandom).
	 * 정책을 항상 통과하도록 만들고, 혹시 연속 문자가 나오면 다시 만든다.
	 */
	public static String generateTemp(String userNo) {
		while (true) {
			List<Character> chars = new ArrayList<>(TEMP_LEN);
			chars.add(pick(UPPER));
			chars.add(pick(LOWER));
			chars.add(pick(DIGIT));
			chars.add(pick(SPECIAL));
			String all = UPPER + LOWER + DIGIT + SPECIAL;
			while (chars.size() < TEMP_LEN) {
				chars.add(pick(all));
			}
			Collections.shuffle(chars, RANDOM);

			StringBuilder sb = new StringBuilder(TEMP_LEN);
			chars.forEach(sb::append);
			String pw = sb.toString();
			try {
				validate(userNo, pw);
				return pw;
			} catch (BizException retry) {
				// 드물게 aaa 같은 연속 문자·사번 포함이 나오면 다시 생성
			}
		}
	}

	private static char pick(String s) {
		return s.charAt(RANDOM.nextInt(s.length()));
	}
}
