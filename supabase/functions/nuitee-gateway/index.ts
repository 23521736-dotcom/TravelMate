import { serve } from "https://deno.land/std@0.224.0/http/server.ts";

const API_BASE = "https://api.liteapi.travel/v3.0";
const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};

type Payload = Record<string, unknown>;

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

function object(value: unknown, field: string): Payload {
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    throw new Error(`${field} không hợp lệ.`);
  }
  return value as Payload;
}

function text(value: unknown, field: string, maxLength = 200): string {
  if (typeof value !== "string" || !value.trim() || value.trim().length > maxLength) {
    throw new Error(`${field} không hợp lệ.`);
  }
  return value.trim();
}

function integer(value: unknown, field: string, min: number, max: number): number {
  if (!Number.isInteger(value) || Number(value) < min || Number(value) > max) {
    throw new Error(`${field} không hợp lệ.`);
  }
  return Number(value);
}

function isoDate(value: unknown, field: string): string {
  const date = text(value, field, 10);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) throw new Error(`${field} không hợp lệ.`);
  const parsed = new Date(`${date}T00:00:00Z`);
  if (Number.isNaN(parsed.getTime()) || parsed.toISOString().slice(0, 10) !== date) {
    throw new Error(`${field} không hợp lệ.`);
  }
  return date;
}

async function providerRequest(path: string, init: RequestInit = {}): Promise<Response> {
  const key = Deno.env.get("NUITEE_API_KEY");
  if (!key) throw new Error("Supabase chưa được cấu hình secret NUITEE_API_KEY.");
  return await fetch(`${API_BASE}${path}`, {
    ...init,
    signal: AbortSignal.timeout(15_000),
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
    const query = new URLSearchParams({ limit: String(limit) });
    const hasLatitude = params.latitude !== undefined;
    const hasLongitude = params.longitude !== undefined;
    if (hasLatitude || hasLongitude) {
      if (!hasLatitude || !hasLongitude || typeof params.latitude !== "number" ||
          typeof params.longitude !== "number" || !Number.isFinite(params.latitude) ||
          !Number.isFinite(params.longitude) || params.latitude < -90 || params.latitude > 90 ||
          params.longitude < -180 || params.longitude > 180) {
        throw new Error("Cần tọa độ hợp lệ gồm vĩ độ và kinh độ.");
      }
      const radius = params.radiusKm == null ? 3 : integer(params.radiusKm, "radiusKm", 1, 50);
      query.set("latitude", String(params.latitude));
      query.set("longitude", String(params.longitude));
      query.set("radius", String(radius * 1000));
    } else {
      query.set("cityName", text(params.city, "city", 100));
      const countryCode = text(params.countryCode, "countryCode", 2);
      if (!/^[a-z]{2}$/i.test(countryCode)) throw new Error("countryCode phải là mã ISO-2.");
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
      throw new Error("Cần từ 1 đến 20 hotelIds hợp lệ.");
    }
    const checkin = isoDate(params.checkin, "checkin");
    const checkout = isoDate(params.checkout, "checkout");
    if (checkout <= checkin) throw new Error("Ngày checkout phải sau checkin.");
    if (typeof params.currency !== "string" || !/^[A-Z]{3}$/.test(params.currency)) {
      throw new Error("currency phải là mã ISO-4217.");
    }
    const nationality = text(params.guestNationality, "guestNationality", 2);
    if (!/^[a-z]{2}$/i.test(nationality)) throw new Error("guestNationality phải là mã ISO-2.");
    if (!Array.isArray(params.occupancies) || params.occupancies.length < 1 || params.occupancies.length > 8) {
      throw new Error("occupancies không hợp lệ.");
    }
    for (const value of params.occupancies) {
      const occupancy = object(value, "occupancy");
      integer(occupancy.adults, "adults", 1, 8);
      const ages = occupancy.childrenAges;
      if (ages !== undefined && (!Array.isArray(ages) || ages.length > 8 ||
          ages.some((age) => !Number.isInteger(age) || Number(age) < 0 || Number(age) > 17))) {
        throw new Error("childrenAges không hợp lệ.");
      }
    }
    return await providerRequest("/hotels/rates", {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ ...params, checkin, checkout, guestNationality: nationality.toUpperCase() }),
    });
  }

  return json({ error: "Không hỗ trợ thao tác này." }, 400);
}

serve(async (request) => {
  if (request.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (request.method !== "POST") return json({ error: "Chỉ hỗ trợ POST." }, 405);

  try {
    const payload = object(await request.json(), "request");
    const upstream = await handleRequest(payload);
    const responseBody = await upstream.text();
    return new Response(responseBody, {
      status: upstream.status,
      headers: corsHeaders,
    });
  } catch (error) {
    const message = error instanceof Error ? error.message : "Lỗi xử lý yêu cầu.";
    const status = message.includes("không hợp lệ") || message.includes("phải") ||
      message.includes("Cần") || message.includes("checkout")
      ? 400
      : 502;
    return json({ error: message }, status);
  }
});
