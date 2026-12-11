package cg.cmmn.util;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * 값 비교·검사 공통 (넥사크로에서 온 값은 null과 ""가 섞여 오고, 숫자는 BigDecimal/문자열이 섞여 온다)
 */
public final class ValueUtil {

	private ValueUtil() {
	}

	public static boolean isBlank(Object o) {
		return o == null || o.toString().isBlank();
	}

	/** null과 ""는 같은 값, 숫자는 크기로 비교 (1000 == 1000.00) */
	public static boolean sameValue(Object a, Object b) {
		if (isBlank(a) && isBlank(b)) {
			return true;
		}
		if (isBlank(a) || isBlank(b)) {
			return false;
		}
		if (a instanceof Number || b instanceof Number) {
			try {
				return new BigDecimal(a.toString()).compareTo(new BigDecimal(b.toString())) == 0;
			} catch (NumberFormatException e) {
				return false;
			}
		}
		return a.toString().equals(b.toString());
	}

	/** Oracle VARCHAR2 길이 검사용 (UTF-8 한글 1자 = 3바이트) */
	public static int utf8Bytes(Object o) {
		return o == null ? 0 : o.toString().getBytes(StandardCharsets.UTF_8).length;
	}

	public static BigDecimal toDecimal(Object o) {
		return isBlank(o) ? null : new BigDecimal(o.toString().trim());
	}
}
