package cg.ins.cmmn.ai;

import javax.annotation.Resource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 설정(ai.provider)에 따라 실제 구현을 고른다.
 *  - claude : Claude API (운영·시연)
 *  - fake   : 가짜 응답 (테스트, 키 없는 개발 환경)
 *  - off    : 사용 안 함 (호출 없이 "사용 중지" 결과)
 * 업무 코드는 AiClient만 알고, 공급자가 바뀌어도 고칠 필요가 없다.
 */
@Component("aiClient")
public class AiClientRouter implements AiClient {

	@Value("${ai.provider:off}")
	private String provider;

	@Resource(name = "claudeAiClient")
	private ClaudeAiClient claude;

	@Resource(name = "fakeAiClient")
	private FakeAiClient fake;

	@Override
	public Outcome review(String systemPrompt, String userPrompt) {
		switch (provider) {
			case "claude": return claude.review(systemPrompt, userPrompt);
			case "fake":   return fake.review(systemPrompt, userPrompt);
			default:       return Outcome.fail(null, "AI 심사 보조가 꺼져 있습니다. (ai.provider)");
		}
	}

	public String provider() {
		return provider;
	}
}
