// safe-zone quality-gate demo (branch sonar-gate-check, never merged): a real bug that compiles and passes the
// tests, so only SonarQube catches it. Array.sort() without a compare function sorts numbers as strings:
// [10, 9, 1] becomes [1, 10, 9]. SonarQube rule typescript:S2871 (reliability, high) -> quality gate FAILED.
export function sortedPrices(prices: number[]): number[] {
  return [...prices].sort();
}
