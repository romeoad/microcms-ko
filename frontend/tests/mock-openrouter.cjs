const http = require("node:http");

let mode = "success";
let calls = [];

function json(response, status, value) {
  response.writeHead(status, { "Content-Type": "application/json" });
  response.end(JSON.stringify(value));
}

function readJson(request) {
  return new Promise((resolve, reject) => {
    let body = "";
    request.setEncoding("utf8");
    request.on("data", (chunk) => { body += chunk; });
    request.on("end", () => {
      try { resolve(JSON.parse(body)); } catch (error) { reject(error); }
    });
    request.on("error", reject);
  });
}

http.createServer(async (request, response) => {
  if (request.method === "GET" && request.url === "/health") return json(response, 200, { ok: true });
  if (request.method === "GET" && request.url === "/calls") return json(response, 200, calls);
  if (request.method === "POST" && request.url === "/control") {
    mode = (await readJson(request)).mode ?? "success";
    calls = [];
    return json(response, 200, { ok: true });
  }
  if (request.method !== "POST" || request.url !== "/chat/completions") {
    return json(response, 404, { error: "Not found" });
  }
  calls.push({ authorization: request.headers.authorization, body: await readJson(request) });
  if (mode === "quota") return json(response, 429, { error: "rate limited" });
  if (mode === "timeout") return json(response, 408, { error: "timeout" });
  if (mode === "invalid") {
    return json(response, 200, { choices: [{ finish_reason: "stop", message: { content: "{}" } }] });
  }
  const content = JSON.stringify({
    subtitle: "Growing together",
    tags: ["gardens", "community"],
    exchanges: [
      { question: "What inspired your interest?", answer: "[Insert the interviewee's answer.]" },
      { question: "What comes next?", answer: "[Insert a verified answer.]" },
    ],
  });
  const answer = { choices: [{ finish_reason: "stop", message: { content } }] };
  if (mode === "slow") return setTimeout(() => json(response, 200, answer), 1500);
  return json(response, 200, answer);
}).listen(8082, "127.0.0.1");
