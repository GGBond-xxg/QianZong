//! Integer-only ledger arithmetic. -1 is the FFI error sentinel; sums use MIN.
const MAX: i128 = 9_000_000_000_000_000;

pub fn parse_decimal(text: &str, scale: u32) -> Option<i64> {
    if scale > 8 || text.is_empty() || text.len() > 32 { return None; }
    let mut parts = text.split('.');
    let whole = parts.next()?;
    let fraction = parts.next();
    if parts.next().is_some() || whole.is_empty() || !whole.bytes().all(|c| c.is_ascii_digit()) { return None; }
    let frac = fraction.unwrap_or("");
    if fraction.is_some() && frac.is_empty() || frac.len() > scale as usize || !frac.bytes().all(|c| c.is_ascii_digit()) { return None; }
    let base = 10_i128.pow(scale);
    let integer = whole.parse::<i128>().ok()?.checked_mul(base)?;
    let decimal = if frac.is_empty() { 0 } else { frac.parse::<i128>().ok()? * 10_i128.pow(scale - frac.len() as u32) };
    let result = integer.checked_add(decimal)?;
    if result > MAX { None } else { Some(result as i64) }
}

pub fn convert(amount: i64, from_scale: u32, to_scale: u32, rate: i64) -> Option<i64> {
    if amount < 0 || rate <= 0 || from_scale > 8 || to_scale > 8 { return None; }
    let numerator = (amount as i128).checked_mul(rate as i128)?.checked_mul(10_i128.pow(to_scale))?;
    let denominator = 100_000_000_i128 * 10_i128.pow(from_scale);
    let result = numerator.checked_add(denominator / 2)? / denominator;
    if result > MAX { None } else { Some(result as i64) }
}

pub fn total(values: &[i64]) -> Option<i64> {
    let sum: i128 = values.iter().map(|v| *v as i128).sum();
    if sum.abs() > MAX { None } else { Some(sum as i64) }
}

#[no_mangle]
pub unsafe extern "C" fn qz_parse(ptr: *const u8, len: usize, scale: u32) -> i64 {
    if ptr.is_null() || len > 32 { return -1; }
    std::str::from_utf8(std::slice::from_raw_parts(ptr, len)).ok().and_then(|s| parse_decimal(s, scale)).unwrap_or(-1)
}
#[no_mangle]
pub extern "C" fn qz_convert(amount: i64, from: u32, to: u32, rate: i64) -> i64 { convert(amount, from, to, rate).unwrap_or(-1) }
#[no_mangle]
pub unsafe extern "C" fn qz_sum(ptr: *const i64, len: usize) -> i64 {
    if len == 0 { return 0; }
    if ptr.is_null() { return i64::MIN; }
    total(std::slice::from_raw_parts(ptr, len)).unwrap_or(i64::MIN)
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn decimal_exactness() { assert_eq!(parse_decimal("0.29", 2), Some(29)); assert_eq!(parse_decimal("123", 0), Some(123)); assert_eq!(parse_decimal("0.00000001", 8), Some(1)); }
    #[test] fn rejects_bad_input() { for s in ["-1", "NaN", "1e4", "1.001", "1.", " 1", "1,000", "", ".5", "99999999999999999999999999999999"] { assert_eq!(parse_decimal(s, 2), None, "{s}"); } }
    #[test] fn currency_scales() { assert_eq!(convert(100, 2, 2, 725_000_000), Some(725)); assert_eq!(convert(1000, 0, 2, 4_800_000), Some(4800)); assert_eq!(convert(725, 2, 0, 2_000_000_000), Some(145)); }
    #[test] fn round_half_up() { assert_eq!(convert(1, 2, 2, 150_000_000), Some(2)); assert_eq!(convert(1, 2, 2, 149_000_000), Some(1)); }
    #[test] fn overflow_and_invalid_rate() { assert_eq!(convert(i64::MAX, 0, 8, i64::MAX), None); assert_eq!(convert(1, 2, 2, 0), None); assert_eq!(total(&[9_000_000_000_000_000,1]), None); }
    #[test] fn signed_balance() { assert_eq!(total(&[10000,-3000,-2000]),Some(5000)); assert_eq!(total(&[]),Some(0)); }
    #[test] fn fractional_asset() { assert_eq!(convert(6500000, 2, 2, 12345678),Some(802469)); }
}
