import assert from "node:assert/strict";
import { randomUUID } from "node:crypto";

import { HttpAgent } from "@ag-ui/client";

const baseUrl = process.env.MUCHABO_BASE_URL ?? "http://127.0.0.1:8080";
const chatbotId =
  process.env.MUCHABO_CHATBOT_ID ?? "123e4567-e89b-12d3-a456-426614174000";
const endpoint = `${baseUrl}/public/chatbots/${chatbotId}/runs`;

const failingAgent = new HttpAgent({ url: endpoint });
failingAgent.addMessage({
  id: randomUUID(),
  role: "user",
  content: "Trigger the controlled provider failure for this run.",
});

let runErrorMessage;
await failingAgent.runAgent({}, {
  onRunErrorEvent: ({ event }) => {
    runErrorMessage = event.message;
  },
});

assert.equal(
  runErrorMessage,
  "The response could not be generated. Please try again.",
  "client should receive the sanitized RUN_ERROR message",
);

console.log("AG-UI HttpAgent RUN_ERROR check passed.");
