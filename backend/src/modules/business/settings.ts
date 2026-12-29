import type { Db } from '../../db/pool.js';

/** Platform-wide business rules, editable by admins. */
export interface PlatformSettings {
  defaultCommissionBps: number;
  defaultMinOrderCentavos: number;
  platformDeliveryCutCentavos: number;
  newCustomerOrderLimitCentavos: number;
  newCustomerDeliveredThreshold: number;
  maxFailedDeliveries: number;
  platformCoversFailedDelivery: boolean;
  supportPhone: string | null;
  supportFacebookUrl: string | null;
  latestAndroidVersionCode: number;
  androidDownloadUrl: string | null;
  gcashEnabled: boolean;
  gcashAccountName: string | null;
  gcashMobileNumber: string | null;
  pabiliServiceFeeCentavos: number;
  pabiliPlatformCutCentavos: number;
  baseDeliveryFeeCentavos: number;
  baseDeliveryDistanceKm: number;
  extraKmFeeCentavos: number;
  maxDeliveryDistanceKm: number;
  updatedAt: Date;
}

interface SettingsRow {
  default_commission_bps: number;
  default_min_order_centavos: number;
  platform_delivery_cut_centavos: number;
  new_customer_order_limit_centavos: number;
  new_customer_delivered_threshold: number;
  max_failed_deliveries: number;
  platform_covers_failed_delivery: boolean;
  support_phone: string | null;
  support_facebook_url: string | null;
  latest_android_version_code: number;
  android_download_url: string | null;
  gcash_enabled: boolean;
  gcash_account_name: string | null;
  gcash_mobile_number: string | null;
  pabili_service_fee_centavos: number;
  pabili_platform_cut_centavos: number;
  base_delivery_fee_centavos: number;
  base_delivery_distance_km: string | number;
  extra_km_fee_centavos: number;
  max_delivery_distance_km: string | number;
  updated_at: Date;
}

export async function getSettings(db: Db): Promise<PlatformSettings> {
  const { rows } = await db.query<SettingsRow>('SELECT * FROM platform_settings WHERE id');
  const s = rows[0]!;
  return {
    defaultCommissionBps: s.default_commission_bps,
    defaultMinOrderCentavos: s.default_min_order_centavos,
    platformDeliveryCutCentavos: s.platform_delivery_cut_centavos,
    newCustomerOrderLimitCentavos: s.new_customer_order_limit_centavos,
    newCustomerDeliveredThreshold: s.new_customer_delivered_threshold,
    maxFailedDeliveries: s.max_failed_deliveries,
    platformCoversFailedDelivery: s.platform_covers_failed_delivery,
    supportPhone: s.support_phone,
    supportFacebookUrl: s.support_facebook_url,
    latestAndroidVersionCode: s.latest_android_version_code,
    androidDownloadUrl: s.android_download_url,
    gcashEnabled: s.gcash_enabled,
    gcashAccountName: s.gcash_account_name,
    gcashMobileNumber: s.gcash_mobile_number,
    pabiliServiceFeeCentavos: s.pabili_service_fee_centavos,
    pabiliPlatformCutCentavos: s.pabili_platform_cut_centavos,
    baseDeliveryFeeCentavos: s.base_delivery_fee_centavos,
    baseDeliveryDistanceKm: Number(s.base_delivery_distance_km),
    extraKmFeeCentavos: s.extra_km_fee_centavos,
    maxDeliveryDistanceKm: Number(s.max_delivery_distance_km),
    updatedAt: s.updated_at,
  };
}

/** Column for each settings field, for partial updates. */
export const SETTINGS_COLUMNS: Record<Exclude<keyof PlatformSettings, 'updatedAt'>, string> = {
  defaultCommissionBps: 'default_commission_bps',
  defaultMinOrderCentavos: 'default_min_order_centavos',
  platformDeliveryCutCentavos: 'platform_delivery_cut_centavos',
  newCustomerOrderLimitCentavos: 'new_customer_order_limit_centavos',
  newCustomerDeliveredThreshold: 'new_customer_delivered_threshold',
  maxFailedDeliveries: 'max_failed_deliveries',
  platformCoversFailedDelivery: 'platform_covers_failed_delivery',
  supportPhone: 'support_phone',
  supportFacebookUrl: 'support_facebook_url',
  latestAndroidVersionCode: 'latest_android_version_code',
  androidDownloadUrl: 'android_download_url',
  gcashEnabled: 'gcash_enabled',
  gcashAccountName: 'gcash_account_name',
  gcashMobileNumber: 'gcash_mobile_number',
  pabiliServiceFeeCentavos: 'pabili_service_fee_centavos',
  pabiliPlatformCutCentavos: 'pabili_platform_cut_centavos',
  baseDeliveryFeeCentavos: 'base_delivery_fee_centavos',
  baseDeliveryDistanceKm: 'base_delivery_distance_km',
  extraKmFeeCentavos: 'extra_km_fee_centavos',
  maxDeliveryDistanceKm: 'max_delivery_distance_km',
};

export interface MoneySplit {
  commissionBps: number;
  commissionCentavos: number;
  storePayoutCentavos: number;
  platformFeeCentavos: number;
  riderEarningCentavos: number;
}

/**
 * How one order's money is divided. Commission is rounded to the nearest
 * centavo (half up). The platform's cut of the delivery fee can never exceed
 * the fee itself.
 */
export function splitOrderMoney(subtotalCentavos: number, deliveryFeeCentavos: number, commissionBps: number, deliveryCutCentavos: number): MoneySplit {
  const commissionCentavos = Math.round((subtotalCentavos * commissionBps) / 10_000);
  const platformFeeCentavos = Math.min(deliveryCutCentavos, deliveryFeeCentavos);
  return {
    commissionBps,
    commissionCentavos,
    storePayoutCentavos: subtotalCentavos - commissionCentavos,
    platformFeeCentavos,
    riderEarningCentavos: deliveryFeeCentavos - platformFeeCentavos,
  };
}

/**
 * Extra distance surcharge beyond the included base radius (e.g. >3 km at +₱10/km).
 * Rounded up to the next whole kilometer so partial extra km still cover rider fuel.
 */
export function computeExtraDistanceFeeCentavos(
  distanceKm: number,
  settings: Pick<PlatformSettings, 'baseDeliveryDistanceKm' | 'extraKmFeeCentavos'>,
): number {
  const extraKm = Math.max(0, Math.ceil(distanceKm - settings.baseDeliveryDistanceKm));
  return extraKm * settings.extraKmFeeCentavos;
}

/** Regular delivery fee for a barangay at the given distance from Poblacion. */
export function computeDeliveryFeeCentavos(
  distanceKm: number,
  settings: Pick<PlatformSettings, 'baseDeliveryFeeCentavos' | 'baseDeliveryDistanceKm' | 'extraKmFeeCentavos'>,
): number {
  return settings.baseDeliveryFeeCentavos + computeExtraDistanceFeeCentavos(distanceKm, settings);
}

/** Pabili service fee for a barangay: base Pabili fee + 100% of extra-km surcharge for the rider. */
export function computePabiliFeeCentavos(
  distanceKm: number,
  settings: Pick<PlatformSettings, 'pabiliServiceFeeCentavos' | 'baseDeliveryDistanceKm' | 'extraKmFeeCentavos'>,
): number {
  return settings.pabiliServiceFeeCentavos + computeExtraDistanceFeeCentavos(distanceKm, settings);
}
