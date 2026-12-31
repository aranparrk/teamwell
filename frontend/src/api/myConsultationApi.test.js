import { afterEach, describe, expect, it } from "vitest";
import client from "./client";
import { getMyConsultations } from "./myConsultationApi";
import { getMyProfile } from "./myProfileApi";

const originalAdapter = client.defaults.adapter;

describe("myConsultationApi, myProfileApi", () => {
  afterEach(() => {
    client.defaults.adapter = originalAdapter;
  });

  it("UT-FE-EMP-065 상담 일정과 명부 정보를 명세의 주소로 부르고 data를 꺼내 준다", async () => {
    const calls = [];
    client.defaults.adapter = async (config) => {
      calls.push(config);
      return {
        status: 200,
        statusText: "",
        headers: {},
        config,
        data: { data: { ok: calls.length } },
      };
    };

    const consultations = await getMyConsultations({ status: "SCHEDULED" });
    const profile = await getMyProfile();

    expect(calls.map(({ method, url }) => `${method} ${url}`)).toEqual([
      "get /employees/me/consultations",
      "get /employees/me/profile",
    ]);
    expect(calls[0].params).toEqual({ status: "SCHEDULED" });
    expect(consultations).toEqual({ ok: 1 });
    expect(profile).toEqual({ ok: 2 });
  });
});
