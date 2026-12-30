import type { UpdateList, UpdateLister } from "../src/updates-tier";
import first from "./index.json";
import october from "./months/2026-10.json";

/**
 * The dev build's update list tier (npm run build:dev), in place of src/default-tier.ts:
 * the test data, index.json and months/2026-10.json, without html-service.
 */
export function defaultTier(): UpdateLister {
  return {
    list: function (month, ok, err) {
      if (!month) {
        ok(first as UpdateList);
      } else if (month === "2026-10") {
        ok(october as UpdateList);
      } else {
        err("no test data of " + month);
      }
    },
  };
}
