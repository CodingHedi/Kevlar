import { escapeHtml } from "./html.js";

/** The HTML of the page of one product. */
export function renderProduct(product) {
  return `<article class="product">
  <h1>${escapeHtml(product.name)}</h1>
  <p class="price">${product.price.toFixed(2)} €</p>
</article>`;
}
