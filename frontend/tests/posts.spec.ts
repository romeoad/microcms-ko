import { expect, test } from "@playwright/test";
import { readFile, unlink, writeFile } from "node:fs/promises";

const storeFile = process.env.PLAYWRIGHT_STORE_FILE!;
const seed = [
  {
    id: "post-1",
    title: "First post",
    subtitle: "First subtitle",
    post: "First content\nwith two lines",
    tags: ["spring", "testing"],
    interviewee: "Alex",
    author: "Sam",
    created_at: "2026-01-02",
    updated_at: "2026-01-03",
  },
  {
    id: "post-2",
    title: "Second post",
    post: "Second content",
    tags: [],
    created_at: "2026-02-02",
    updated_at: "2026-02-02",
  },
];

test.beforeEach(async () => {
  await writeFile(storeFile, JSON.stringify(seed));
});

test.afterAll(async () => {
  await unlink(storeFile).catch(() => {});
});

test("lists posts and opens full post details", async ({ page }) => {
  await page.goto("/");

  const entries = page.getByRole("list").getByRole("listitem");
  const firstPost = entries.filter({
    has: page.getByRole("link", { name: "First post" }),
  });
  const title = firstPost.getByRole("link");
  const metadata = firstPost.locator(".post-metadata");
  await expect(page.getByRole("table")).toHaveCount(0);
  await expect(entries).toHaveCount(2);
  await expect(title).toHaveCSS("font-family", /Roboto/);
  await expect(title).toHaveCSS("font-size", "25.6px");
  await expect(title).toHaveCSS("font-weight", "700");
  await expect(title).toHaveCSS("text-decoration-line", "none");
  await expect(metadata).toHaveCSS("font-size", "16px");
  await expect(metadata.locator("span")).toHaveText([
    "by: Sam",
    "created: 2026-01-02",
    "modified: 2026-01-03",
  ]);
  await expect(metadata.locator("strong")).toHaveText([
    "Sam",
    "2026-01-02",
    "2026-01-03",
  ]);
  const [rowWidth, createdWidth, modifiedWidth] = await metadata.evaluate(
    (row) => {
      const [, created, modified] = row.children;
      return [row, created, modified].map(
        (element) => element.getBoundingClientRect().width,
      );
    },
  );
  expect(createdWidth).toBeCloseTo(rowWidth * 0.2, 1);
  expect(modifiedWidth).toBeCloseTo(rowWidth * 0.2, 1);

  await title.click();
  await expect(page).toHaveURL("/posts/post-1");
  await expect(page.getByText("post-1")).toBeVisible();
  await expect(page.getByText("First subtitle")).toBeVisible();
  await expect(page.getByText("First content\nwith two lines")).toBeVisible();
  const tags = page.getByRole("list", { name: "Tags" }).getByRole("listitem");
  await expect(tags).toHaveText(["spring", "testing"]);
  await expect(tags.first()).toHaveCSS("background-color", "rgb(228, 231, 236)");
  await expect(page.getByText("Alex")).toBeVisible();
  const [authorTop, intervieweeTop, createdTop, updatedTop] = await page
    .locator(".details dt")
    .filter({ hasText: /^(Author|Interviewee|Created at|Updated at)$/ })
    .evaluateAll((labels) =>
      labels.map((label) => label.getBoundingClientRect().top),
    );
  expect(authorTop).toBeCloseTo(intervieweeTop);
  expect(createdTop).toBeCloseTo(updatedTop);
  expect(createdTop).toBeGreaterThan(authorTop);

  await page.getByRole("link", { name: /All posts/ }).click();
  await expect(firstPost).toHaveAttribute("aria-current", "true");
  await expect(firstPost).toHaveCSS("background-color", "rgb(234, 241, 255)");
});

test("shows 404 for an unknown post", async ({ page }) => {
  const response = await page.goto("/posts/missing");
  expect(response?.status()).toBe(404);
  await expect(page.getByRole("heading", { name: /could not be found/i })).toBeVisible();
});

test("shows an empty state when there are no posts", async ({ page }) => {
  await writeFile(storeFile, "[]");
  await page.goto("/");
  await expect(page.getByText("No posts yet.")).toBeVisible();
});

test("creates a post and returns it in the list", async ({ page }) => {
  await page.goto("/new-post");
  await page.getByLabel("Title", { exact: true }).fill("Created from UI");
  await page.getByLabel("Post", { exact: true }).fill("Post body");
  await page.getByLabel(/Subtitle/).fill("New subtitle");
  await page.getByLabel("Author").fill("Taylor");
  await page.getByLabel(/Tags/).fill("nextjs, tests");
  await page.getByRole("button", { name: "Create post" }).click();

  await expect(page).toHaveURL(/\/posts\/.+/);
  await expect(page.getByRole("heading", { name: "Created from UI" })).toBeVisible();
  await expect(
    page.getByRole("list", { name: "Tags" }).getByRole("listitem"),
  ).toHaveText(["nextjs", "tests"]);

  await page.goto("/");
  await expect(page.getByRole("link", { name: "Created from UI" })).toBeVisible();
});

test("requires a title and body before creating", async ({ page }) => {
  await page.goto("/new-post");
  const title = page.getByLabel("Title", { exact: true });
  const body = page.getByLabel("Post", { exact: true });

  await title.fill("Only a title");
  await page.getByRole("button", { name: "Create post" }).click();
  await expect(body).toHaveJSProperty("validity.valid", false);
  await expect(page).toHaveURL("/new-post");
});

test("only removes from details and cancellation preserves the post", async ({
  page,
}) => {
  await page.goto("/");
  await expect(page.getByRole("button", { name: "Remove post" })).toHaveCount(0);

  await page.goto("/posts/post-1");
  await page.getByRole("button", { name: "Remove post" }).click();
  await page.getByRole("button", { name: "Cancel" }).click();
  await expect(page.getByText("First content\nwith two lines")).toBeVisible();
  await expect(readFile(storeFile, "utf8")).resolves.toContain('"post-1"');
});

test("confirms deletion, keeps other posts, and returns to the list", async ({
  page,
}) => {
  await page.goto("/posts/post-1");
  await page.getByRole("button", { name: "Remove post" }).click();
  await page.getByRole("button", { name: "Confirm removal" }).click();

  await expect(page).toHaveURL("/");
  await expect(page.getByRole("link", { name: "First post" })).toHaveCount(0);
  await expect(page.getByRole("link", { name: "Second post" })).toBeVisible();
  await expect(readFile(storeFile, "utf8")).resolves.not.toContain('"post-1"');

  const response = await page.goto("/posts/post-1");
  expect(response?.status()).toBe(404);
});
