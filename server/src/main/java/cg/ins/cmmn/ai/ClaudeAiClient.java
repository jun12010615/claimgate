package cg.ins.cmmn.ai;

import java.time.Duration;
import java.util.Optional;

import javax.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicIoException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.CredentialResolutionException;
import com.anthropic.errors.NoCredentialsException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.StructuredMessage;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;

/**
 * Claude API 호출 (공식 Java SDK)
 *
 * <pre>
 *  - 인증: 환경변수 ANTHROPIC_API_KEY (또는 ant auth login 프로필). 키는 코드·설정 파일에 두지 않는다
 *  - 구조화 출력: AiReview 클래스에서 만든 JSON 스키마로 응답 형식을 강제 → 파싱 실패가 없음
 *  - 응답 거절(refusal) 시 서버 쪽 fallback 모델로 자동 재시도 (실제 응답 모델은 MODEL_ID에 기록)
 *  - 클라이언트는 처음 쓸 때 만든다 → 키가 없어도 애플리케이션 기동·다른 업무에는 영향 없음
 * </pre>
 */
@Component("claudeAiClient")
public class ClaudeAiClient implements AiClient {

	private static final Logger LOG = LoggerFactory.getLogger(ClaudeAiClient.class);

	@Value("${ai.model:claude-opus-5-5}")
	private String model;

	@Value("${ai.effort:medium}")
	private String effort;

	@Value("${ai.timeout.sec:55}")
	private int timeoutSec;

	private volatile AnthropicClient client;

	@Override
	public Outcome review(String systemPrompt, String userPrompt) {
		try {
			StructuredMessageCreateParams<AiReview> params = com.anthropic.models.beta.messages.MessageCreateParams.builder()
					.model(model)
					.maxTokens(16000L)
					.system(systemPrompt)
					.addUserMessage(userPrompt)
					.fallbacksDefault()
					.addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
					.outputConfig(AiReview.class, BetaOutputConfig.Effort.of(effort))
					.build();

			StructuredMessage<AiReview> res = client().beta().messages().create(params);

			String usedModel = res.model().asString();
			long in  = res.usage().inputTokens();
			long out = res.usage().outputTokens();
			Optional<BetaStopReason> stop = res.stopReason();

			if (stop.isPresent() && BetaStopReason.REFUSAL.equals(stop.get())) {
				return new Outcome(RSLT_REFUSED, null, usedModel, in, out, "AI가 이 요청에 대한 응답을 거절했습니다.");
			}
			if (stop.isPresent() && BetaStopReason.MAX_TOKENS.equals(stop.get())) {
				return new Outcome(RSLT_FAIL, null, usedModel, in, out, "AI 응답이 너무 길어 중간에 끊겼습니다.");
			}
			AiReview review = res.content().stream()
					.flatMap(b -> b.text().stream())
					.map(t -> t.text())
					.findFirst()
					.orElse(null);
			if (review == null) {
				return new Outcome(RSLT_FAIL, null, usedModel, in, out, "AI 응답에 검토 결과가 없습니다.");
			}
			return new Outcome(RSLT_OK, review, usedModel, in, out, null);

		} catch (NoCredentialsException | CredentialResolutionException | UnauthorizedException e) {
			LOG.warn("[AI] 인증 실패: {}", e.getClass().getSimpleName());
			return Outcome.fail(model, "AI 인증 정보(API 키)가 없거나 올바르지 않습니다. 관리자에게 문의하세요.");
		} catch (RateLimitException e) {
			return Outcome.fail(model, "AI 사용량이 많아 잠시 후 다시 시도해 주세요.");
		} catch (AnthropicServiceException e) {
			LOG.warn("[AI] API 오류 status={}", e.statusCode());
			return Outcome.fail(model, "AI 서비스 오류로 검토하지 못했습니다. (상태 " + e.statusCode() + ")");
		} catch (AnthropicIoException e) {
			LOG.warn("[AI] 통신 오류: {}", e.getMessage());
			return Outcome.fail(model, "AI 서비스와 통신하지 못했습니다. (시간 초과 또는 네트워크)");
		} catch (RuntimeException e) {
			LOG.error("[AI] 예상하지 못한 오류", e);
			return Outcome.fail(model, "AI 검토 중 오류가 발생했습니다.");
		}
	}

	private AnthropicClient client() {
		AnthropicClient c = client;
		if (c == null) {
			synchronized (this) {
				if (client == null) {
					client = AnthropicOkHttpClient.builder()
							.fromEnv()
							.timeout(Duration.ofSeconds(timeoutSec))
							.maxRetries(1)
							.build();
				}
				c = client;
			}
		}
		return c;
	}

	@PreDestroy
	public void close() {
		if (client != null) {
			client.close();
		}
	}
}
