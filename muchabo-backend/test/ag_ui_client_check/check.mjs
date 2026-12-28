import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";

import { HttpAgent, PROTOCOL_VERSION } from "@ag-ui/client";

const baseUrl = process.env.MUCHABO_BASE_URL ?? "http://127.0.0.1:8080";
const chatbotId =
  process.env.MUCHABO_CHATBOT_ID ?? "123e4567-e89b-12d3-a456-426614174000";
const endpoint = `${baseUrl}/public/chatbots/${chatbotId}/runs`;
const capturedRequests = [];
let responseStatus;

const captureFetch = async (url, requestInit) => {
  capturedRequests.push(JSON.parse(requestInit.body));
  const response = await fetch(url, requestInit);
  responseStatus = response.status;
  return response;
};

const agent = new HttpAgent({ url: endpoint, fetch: captureFetch });
agent.addMessages([
  { id: randomUUID(), role: "user", content: "What is Munich?" },
  { id: randomUUID(), role: "assistant", content: "A city in Germany." },
  { id: randomUUID(), role: "user", content: "What country did you mention?" },
]);

const sequence = [];
let streamedText = "";
let fallbackMessage;
let runError;
let runFinished = false;
await agent.runAgent({}, {
  onRunStartedEvent: () => sequence.push("started"),
  onCustomEvent: ({ event }) => {
    if (event.name === "configuration_fallback") {
      fallbackMessage = event.value?.message;
      sequence.push("fallback");
    }
  },
  onTextMessageContentEvent: ({ event }) => {
    streamedText += event.delta;
    sequence.push("text");
  },
  onRunErrorEvent: ({ event }) => {
    runError = event.message;
    sequence.push("error");
  },
  onRunFinishedEvent: () => {
    runFinished = true;
    sequence.push("finished");
  },
});

const request = capturedRequests[0];
assert.equal(responseStatus, 200, "normal request should return HTTP 200");
assert.equal(request.protocolVersion, PROTOCOL_VERSION);
assert.deepEqual(request.state, {});
assert.deepEqual(request.tools, []);
assert.deepEqual(request.context, []);
assert.deepEqual(request.forwardedProps, {});
assert.equal(request.messages.length, 3, "client history must retain all turns");
assert.ok(streamedText.length > 0, "assistant text should stream");
assert.ok(!runError, `successful run returned RUN_ERROR: ${runError}`);
assert.equal(runFinished, true, "successful run should finish");
assert.ok(sequence.indexOf("started") < sequence.indexOf("text"));
if (fallbackMessage !== undefined) {
  assert.equal(
    fallbackMessage,
    "The default agent configuration is being used.",
  );
  assert.ok(sequence.indexOf("fallback") < sequence.indexOf("text"));
}
if (process.env.MUCHABO_EXPECT_FALLBACK === "0") {
  assert.equal(fallbackMessage, undefined, "usable admin configuration has no fallback");
} else {
  assert.equal(
    fallbackMessage,
    "The default agent configuration is being used.",
    "failed admin lookup should announce fallback",
  );
  assert.ok(sequence.indexOf("fallback") < sequence.indexOf("text"));
}

const invalidAgent = new HttpAgent({ url: endpoint, fetch: captureFetch });
invalidAgent.addMessage({
  id: randomUUID(),
  role: "user",
  content: "This request has unsupported state.",
});
invalidAgent.setState({ callerControlled: true });
let rejected = false;
try {
  await invalidAgent.runAgent();
} catch {
  rejected = true;
}
assert.ok(rejected, "nonempty state should be rejected by the runtime");
assert.equal(responseStatus, 422);
assert.deepEqual(capturedRequests.at(-1).state, { callerControlled: true });

const disconnectAgent = new HttpAgent({ url: endpoint, fetch: captureFetch });
disconnectAgent.addMessage({
  id: randomUUID(),
  role: "user",
  content: "Reply with a long streamed answer for the disconnect check.",
});
let observedTextBeforeAbort = false;
try {
  await disconnectAgent.runAgent({}, {
    onTextMessageContentEvent: ({ event }) => {
      if (event.delta) {
        observedTextBeforeAbort = true;
        disconnectAgent.abortRun();
      }
    },
  });
} catch {
  // Aborting the HTTP request is expected to stop the in-flight stream.
}
assert.ok(observedTextBeforeAbort, "disconnect check must abort after first text");

if (process.env.MUCHABO_EXPECT_RUN_ERROR === "1") {
  const failingAgent = new HttpAgent({ url: endpoint, fetch: captureFetch });
  failingAgent.addMessage({
    id: randomUUID(),
    role: "user",
    content: "Trigger the controlled provider failure for this run.",
  });
  let receivedRunError = false;
  let runErrorMessage;
  await failingAgent.runAgent({}, {
    onRunErrorEvent: ({ event }) => {
      receivedRunError = true;
      runErrorMessage = event.message;
    },
  });
  assert.ok(receivedRunError, "client should dispatch onRunErrorEvent");
  assert.equal(
    runErrorMessage,
    "The response could not be generated. Please try again.",
  );
}

console.log("AG-UI HttpAgent interoperability checks passed.");
