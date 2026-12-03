import { readFileSync } from "node:fs";
import process from "node:process";

import { describe, expect, it } from "vitest";

import { ChatbotControllerApi } from "../../src/api/generated/admin-backend/apis/ChatbotControllerApi";
import { ChatbotCreateRequestDTOFromJSON } from "../../src/api/generated/admin-backend/models/ChatbotCreateRequestDTO";
import { Configuration, ResponseError } from "../../src/api/generated/admin-backend/runtime";

const requiredEnv = (name: string): string => {
  const value = process.env[name];
  if (!value) throw new Error(`Provider harness must set ${name}`);
  return value;
};

const fixtures = JSON.parse(
  readFileSync(
    new URL(
      "../../../specs/002-create-configured-chatbot/contracts/fixtures/bot-spec-cases.json",
      import.meta.url
    ),
    "utf8"
  )
) as {
  references: { model: { id: string }; tools: { id: string }[] };
  cases: { id: string; request: unknown }[];
};
const basePath = requiredEnv("CONTRACT_BASE_URL");
const ids = [
  requiredEnv("CONTRACT_MODEL_ID"),
  requiredEnv("CONTRACT_TOOL_1_ID"),
  requiredEnv("CONTRACT_TOOL_2_ID"),
];
const serverId = requiredEnv("CONTRACT_SERVER_ID");
const reader = requiredEnv("CONTRACT_READER");
const writer = requiredEnv("CONTRACT_WRITER");
const noRole = requiredEnv("CONTRACT_NO_ROLE");
const invalidToken = requiredEnv("CONTRACT_INVALID_TOKEN");
const fixtureIds = [
  fixtures.references.model.id,
  ...fixtures.references.tools.map((tool) => tool.id),
];
const api = (token?: string) =>
  new ChatbotControllerApi(new Configuration({ basePath, accessToken: token }));

function request(id: string) {
  const fixture = fixtures.cases.find((item) => item.id === id);
  if (!fixture) throw new Error(`Missing fixture ${id}`);
  let json = JSON.stringify(fixture.request);
  fixtureIds.forEach((fixtureId, index) => {
    json = json.replaceAll(fixtureId, ids[index]);
  });
  return ChatbotCreateRequestDTOFromJSON(JSON.parse(json));
}

async function expectStatus(promise: Promise<unknown>, status: number) {
  try {
    await promise;
    throw new Error(`Expected HTTP ${status}`);
  } catch (error) {
    expect(error).toBeInstanceOf(ResponseError);
    expect((error as ResponseError).response.status).toBe(status);
  }
}

describe("generated chatbot client against provider", () => {
  it.each(["valid-no-tools", "valid-default-and-inactive-tools"])(
    "creates and retrieves %s",
    async (id) => {
      const input = request(id);
      const response = await api(writer).createRaw({
        chatbotCreateRequestDTO: input,
      });
      expect(response.raw.status).toBe(201);
      const created = await response.value();
      expect(created.name).toBe(input.name);
      expect(created.configurations).toHaveLength(1);
      expect(created.configurations[0].modelId).toBe(ids[0]);
      expect(created.configurations[0].prompt).toBe(input._configuration.prompt);
      expect(created.configurations[0].createdAt).toBeInstanceOf(Date);
      const tools = created.configurations[0].tools;
      if (id === "valid-no-tools") expect(tools).toHaveLength(0);
      else {
        expect(tools).toHaveLength(2);
        expect(tools.find((tool) => tool.toolId === ids[1])?.active).toBe(true);
        expect(tools.find((tool) => tool.toolId === ids[2])?.active).toBe(false);
        expect(
          tools.every(
            (tool) =>
              tool.serverId === serverId &&
              tool.serverUrl === "https://example.invalid/mcp"
          )
        ).toBe(true);
      }
      expect(await api(reader).get(created.id)).toEqual(created);
    }
  );

  it.each([
    "invalid-missing-prompt",
    "invalid-temperature-string",
    "invalid-duplicate-tool",
    "invalid-name-over-length-limit",
    "invalid-missing-model",
  ])(
    "rejects fixture %s",
    async (id) => expectStatus(api(writer).create(request(id)), 400)
  );

  it("enforces authentication and authorization", async () => {
    await expectStatus(api().get("00000000-0000-4000-8000-000000000099"), 401);
    await expectStatus(
      api(invalidToken).get("00000000-0000-4000-8000-000000000099"),
      401
    );
    await expectStatus(
      api(noRole).get("00000000-0000-4000-8000-000000000099"),
      403
    );
    await expectStatus(api(reader).create(request("valid-no-tools")), 403);
  });

  it("returns not-found for an authorized reader", async () => {
    await expectStatus(
      api(reader).get("00000000-0000-4000-8000-000000000099"),
      404
    );
  });
});
