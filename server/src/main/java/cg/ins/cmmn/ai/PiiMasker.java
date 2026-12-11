package cg.ins.cmmn.ai;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 외부 AI로 보내기 전 개인정보 가리기.
 *
 * <pre>
 *  - 피보험자 이름(DB에서 알고 있는 값) → [피보험자]
 *  - 주민등록번호 → [주민번호] / 휴대전화·일반전화 → [연락처] / 이메일 → [이메일]
 *  - 계좌번호처럼 보이는 숫자 묶음(숫자 10자리 이상, 하이픈 포함) → [계좌번호]
 *    날짜(2026-12-04)는 숫자가 8자리라 가려지지 않는다 → 사고 경위 분석에 필요한 날짜는 남김
 *  한계: 사고 내용에 적힌 제3자의 이름은 규칙으로 다 찾을 수 없다 (화면 안내 + 접수 단계 교육으로 보완)
 * </pre>
 */
public final class PiiMasker {

	private static final Pattern RRN   = Pattern.compile("\\d{6}\\s?-\\s?[1-8]\\d{6}");
	private static final Pattern PHONE = Pattern.compile("(?<!\\d)(01[016789]|0[2-6]\\d?)[-.\\s]?\\d{3,4}[-.\\s]?\\d{4}(?!\\d)");
	private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
	private static final Pattern DIGIT_GROUP = Pattern.compile("(?<![\\d-])\\d{2,6}(-\\d{2,8}){1,3}(?![\\d-])");

	private PiiMasker() {
	}

	/**
	 * @param text  원문
	 * @param names 가릴 이름들 (피보험자 등, null·한 글자는 무시)
	 */
	public static String mask(String text, String... names) {
		if (text == null || text.isEmpty()) {
			return "";
		}
		String s = text;
		if (names != null) {
			for (String nm : names) {
				if (nm != null && nm.trim().length() >= 2) {
					s = s.replace(nm.trim(), "[피보험자]");
				}
			}
		}
		s = RRN.matcher(s).replaceAll("[주민번호]");
		s = EMAIL.matcher(s).replaceAll("[이메일]");
		s = PHONE.matcher(s).replaceAll("[연락처]");

		Matcher m = DIGIT_GROUP.matcher(s);
		StringBuilder sb = new StringBuilder();
		while (m.find()) {
			int digits = m.group().replace("-", "").length();
			m.appendReplacement(sb, digits >= 10 ? "[계좌번호]" : Matcher.quoteReplacement(m.group()));
		}
		m.appendTail(sb);
		return sb.toString();
	}
}
