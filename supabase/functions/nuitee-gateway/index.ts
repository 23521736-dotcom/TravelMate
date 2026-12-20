import { serve } from "https://deno.land/std@0.224.0/http/server.ts";

const API_BASE = "https://api.liteapi.travel/v3.0";
const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

type Payload = Record<string, unknown>;
class ValidationError extends Error {}
class ConfigurationError extends Error {}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

function object(value: unknown, field: string): Payload {
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    throw new ValidationError(`${field} không hợp lệ.`);
  }
  return value as Payload;
}

function text(value: unknown, field: string, maxLength = 200): string {
  if (typeof value !== "string" || !value.trim() || value.trim().length > maxLength) {
    throw new ValidationError(`${field} không hợp lệ.`);
  }
  return value.trim();
}

function integer(value: unknown, field: string, min: number, max: number): number {
  if (!Number.isInteger(value) || Number(value) < min || Number(value) > max) {
    throw new ValidationError(`${field} không hợp lệ.`);
  }
  return Number(value);
}

function isoDate(value: unknown, field: string): string {
  const date = text(value, field, 10);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) throw new ValidationError(`${field} không hợp lệ.`);
  const parsed = new Date(`${date}T00:00:00Z`);
  if (Number.isNaN(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== date) {
    throw new ValidationError(`${field} không hợp lệ.`);
  }
  return date;
}

async function providerRequest(path: string, init: RequestInit = {}): Promise<Response> {
  const key = Deno.env.get("NUITEE_API_KEY");
  if (!key) throw new ConfigurationError("Supabase chưa được cấu hình secret NUITEE_API_KEY.");
  return await fetch(`${API_BASE}${path}`, {
    ...init,
    signal: AbortSignal.timeout(20_000),
    redirect: "error",
    headers: {
      accept: "application/json",
      "X-API-Key": key,
      ...(init.headers ?? {}),
    },
  });
}

async function handleRequest(payload: Payload): Promise<Response> {
  const action = text(payload.action, "action", 40);
  const params = object(payload.params, "params");

  if (action === "searchHotels") {
    const limit = params.limit == null ? 20 : integer(params.limit, "limit", 1, 50);
    const offset = params.offset == null ? 0 : integer(params.offset, "offset", 0, 10000);
    const query = new URLSearchParams({ limit: String(limit), offset: String(offset) });
    const hasLatitude = params.latitude !== undefined;
    const hasLongitude = params.longitude !== undefined;
    if (hasLatitude || hasLongitude) {
      if (!hasLatitude || !hasLongitude || typeof params.latitude !== "number" ||
          typeof params.longitude !== "number" || !Number.isFinite(params.latitude) ||
          !Number.isFinite(params.longitude) || params.latitude < -90 || params.latitude > 90 ||
          params.longitude < -180 || params.longitude > 180) {
        throw new ValidationError("Cần tọa độ hợp lệ gồm vĩ độ và kinh độ.");
      }
      const radius = params.radiusKm == null ? 3 : integer(params.radiusKm, "radiusKm", 1, 50);
      query.set("latitude", String(params.latitude));
      query.set("longitude", String(params.longitude));
      query.set("radius", String(radius * 1000));
    } else {
      query.set("cityName", text(params.city, "city", 100));
      const countryCode = text(params.countryCode, "countryCode", 2);
      if (!/^[a-z]{2}$/i.test(countryCode)) throw new ValidationError("countryCode phải là mã ISO-2.");
      query.set("countryCode", countryCode.toUpperCase());
    }
    return await providerRequest(`/data/hotels?${query}`);
  }

  if (action === "getHotelDetail" || action === "getHotelReviews") {
    const hotelId = text(params.hotelId, "hotelId", 100);
    if (action === "getHotelDetail") {
      return await providerRequest(`/data/hotel?hotelId=${encodeURIComponent(hotelId)}`);
    }
    const query = new URLSearchParams({ hotelId, limit: "10" });
    if (typeof params.language === "string" && /^[a-z]{2}$/i.test(params.language.trim())) {
      query.set("language", params.language.trim());
    }
    return await providerRequest(`/data/reviews?${query}`);
  }

  if (action === "searchHotelRates") {
    const hotelIds = params.hotelIds;
    if (!Array.isArray(hotelIds) || hotelIds.length < 1 || hotelIds.length > 20 ||
        hotelIds.some((id) => typeof id !== "string" || !id.trim() || id.length > 100)) {
      throw new ValidationError("Cần từ 1 đến 20 hotelIds hợp lệ.");
    }
    const checkin = isoDate(params.checkin, "checkin");
    const checkout = isoDate(params.checkout, "checkout");
    if (checkout <= checkin) throw new ValidationError("Ngày checkout phải sau checkin.");
    if (typeof params.currency !== "string" || !/^[A-Z]{3}$/.test(params.currency)) {
      throw new ValidationError("currency phải là mã ISO-4217.");
    }
    const nationality = text(params.guestNationality, "guestNationality", 2);
    if (!/^[a-z]{2}$/i.test(nationality)) throw new ValidationError("guestNationality phải là mã ISO-2.");
    if (!Array.isArray(params.occupancies) || params.occupancies.length < 1 || params.occupancies.length > 8) {
      throw new ValidationError("occupancies không hợp lệ.");
    }
    for (const value of params.occupancies) {
      const occupancy = object(value, "occupancy");
      integer(occupancy.adults, "adults", 1, 8);
      const ages = occupancy.childrenAges;
      if (ages !== undefined && (!Array.isArray(ages) || ages.length > 8 ||
          ages.some((age) => !Number.isInteger(age) || Number(age) < 0 || Number(age) > 17))) {
        throw new ValidationError("childrenAges không hợp lệ.");
      }
    }
    return await providerRequest("/hotels/rates", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ hotelIds, checkin, checkout, currency: params.currency,
        guestNationality: nationality.toUpperCase(), timeout: 10,
        occupancies: params.occupancies.map((value) => {
          const occupancy = object(value, "occupancy");
          return { adults: occupancy.adults, children: occupancy.childrenAges ?? [] };
        }),
        ...(typeof params.sessionId === "string" && params.sessionId.length <= 200 ? { sessionId: params.sessionId } : {}) }),
    });
  }

  throw new ValidationError("Không hỗ trợ thao tác này.");
}


serve(async (request) => {
  const requestId = crypto.randomUUID();
  const failure = (code: string, message: string, status: number, source = "gateway", upstreamStatus?: number) =>
    json({ error: { code, message, source, requestId, upstreamStatus } }, status);
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method === "GET" && new URL(request.url).searchParams.has("health")) {
    return Deno.env.get("NUITEE_API_KEY") ? json({ status: "configured", version: 2, requestId })
      : failure("CONFIGURATION", "Hotel service is not configured.", 503);
  }
  if (request.method !== "POST") return failure("INVALID_REQUEST", "Only POST is supported.", 405);
  try {
    const payload = object(await request.json(), "request");
    const upstream = await handleRequest(payload);
    const responseBody = await upstream.text();
    if (!upstream.ok) {
      const code = upstream.status === 429 ? "RATE_LIMIT" : upstream.status === 401 || upstream.status === 403 ? "UPSTREAM_AUTH" : "UPSTREAM_ERROR";
      return failure(code, "Hotel provider request failed.", upstream.status === 429 ? 429 : 502, "nuitee", upstream.status);
    }
    let parsed: unknown;
    try { parsed = JSON.parse(responseBody); } catch { return failure("INVALID_RESPONSE", "Invalid provider response.", 502, "nuitee"); }
    if (payload.action === "searchHotelRates" && parsed && typeof parsed === "object" && String(((parsed as Payload).error as Payload)?.code) === "2001") {
      return json({ data: [], status: "NO_AVAILABILITY", requestId });
    }
    if (!parsed || typeof parsed !== "object" || (parsed as Payload).error) return failure("UPSTREAM_ERROR", "Hotel provider returned an error.", 502, "nuitee");
    return json(parsed);
  } catch (error) {
    if (error instanceof ValidationError || error instanceof SyntaxError) return failure("INVALID_REQUEST", error.message, 400);
    if (error instanceof ConfigurationError) return failure("CONFIGURATION", "Hotel service is not configured.", 503);
    return failure("UPSTREAM_UNAVAILABLE", "Hotel provider is temporarily unavailable.", 502, "nuitee");
  }
});
