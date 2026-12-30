import { Inseclient } from "@anclient/semantier";
import { UpdatesTier } from "./updates-tier";
import type { UpdateLister } from "./updates-tier";

/**
 * The page's update list tier: html-service's, at the page's origin (scheme://host:port).
 * Replaced by test/stub-tier.ts in a dev build, npm run build:dev.
 */
export function defaultTier(): UpdateLister {
  return new UpdatesTier(new Inseclient({ urlRoot: window.location.protocol + "//" + window.location.host }));
}
