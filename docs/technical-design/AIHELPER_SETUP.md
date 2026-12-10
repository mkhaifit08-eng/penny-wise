# AIHelper Setup

`AIHelper` uses the ILMU API with the `ilmu-glm-5.3` model. It sends a non-streaming chat-completions request and uses the first text reply.

## Local API key

1. Generate an API key in the [ILMU Console](https://console.ilmu.ai/).
2. From the `SmartSttudentBudgetTracker/` project directory, copy `config/config.txt.example` to `config/config.txt`.
3. Replace the example value with your key:

   ```text
   ILMU_API_KEY=your-real-key
   ```

`config/config.txt` is excluded from Git. Never add the real key to source code, screenshots, logs or commits.

## Behaviour and privacy

- The API endpoint is `https://api.ilmu.ai/v1/chat/completions`.
- The API key is sent only in the HTTP `Authorization` header.
- The helper sends the prompt supplied by the calling feature; callers should include only the minimum information needed for that request.
- A successful response is appended to `ai_log.txt` before `ask` returns it. If the log cannot be written, `AIServiceException` is thrown and the response is withheld.
- `ai_log.txt` is excluded from Git because a reply may contain financial information. Keep it local and do not share it unnecessarily.
- `AIServiceException` reports missing configuration, network/API failures, unusable responses and logging failures. The calling feature must catch it and show an appropriate disclosed fallback.
- AIHelper does not calculate or alter official financial records.

The API key and AI service are not needed to compile or run non-AI application features.
