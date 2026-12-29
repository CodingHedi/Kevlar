/** Calls the back end. `fetch` can be replaced in a test. */
export class ShopApi {
  constructor(baseUrl, { fetch = globalThis.fetch, customer = null } = {}) {
    this.baseUrl = baseUrl;
    this.fetch = fetch;
    this.customer = customer;
  }

  product(id) {
    return this.get(`/products/${encodeURIComponent(id)}`);
  }

  async get(path) {
    const response = await this.fetch(this.baseUrl + path, { headers: this.headers() });
    if (!response.ok) {
      throw new ApiError(response.status);
    }
    return response.json();
  }

  headers() {
    return this.customer === null ? {} : { "X-Customer": this.customer };
  }
}

export class ApiError extends Error {
  constructor(status) {
    super(`The server answered ${status}`);
    this.status = status;
  }
}
