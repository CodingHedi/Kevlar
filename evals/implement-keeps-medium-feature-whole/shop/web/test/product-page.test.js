import assert from "node:assert/strict";
import { test } from "node:test";
import { ApiError, ShopApi } from "../src/api.js";
import { renderProduct } from "../src/product-page.js";

test("shows the name and the price", () => {
  const html = renderProduct({ id: "mug", name: "Mug <big>", price: 8.5 });
  assert.match(html, /Mug &lt;big&gt;/);
  assert.match(html, /8\.50 €/);
});

test("an answer other than 2xx is an error with its status", async () => {
  const api = new ShopApi("http://shop", { fetch: async () => ({ ok: false, status: 404 }) });
  await assert.rejects(api.product("boat"), (error) => error instanceof ApiError && error.status === 404);
});
