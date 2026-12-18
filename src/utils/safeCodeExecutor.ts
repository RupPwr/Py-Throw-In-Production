export interface ValidationResult {
  isValid: boolean;
  errorMessage: string;
}

const DANGEROUS_PATTERNS: Array<{ pattern: RegExp; message: string }> = [
  { pattern: /(\d+)\s*\*\*\s*(\d{6,})/i, message: 'Exponent too large (>100000)' },
  { pattern: /(\d{4,})\s*\*\*\s*(\d{4,})/i, message: 'Both base and exponent too large' },
  { pattern: /\[.*\]\s*\*\s*(\d{8,})/i, message: 'List memory allocation too large' },
  { pattern: /".*"\s*\*\s*(\d{8,})/i, message: 'String memory allocation too large' },
  { pattern: /\d{10000,}/i, message: 'Number literal too large (>10,000 digits)' },
];

export function validateCode(code: string): ValidationResult {
  if (!code.trim()) {
    return { isValid: true, errorMessage: '' };
  }

  for (const item of DANGEROUS_PATTERNS) {
    if (item.pattern.test(code)) {
      return {
        isValid: false,
        errorMessage:
          `Code Blocked - Potential Memory / CPU Overflow!\n\n` +
          `Reason: ${item.message}\n\n` +
          `This calculation is excessively large and may exhaust device RAM.`,
      };
    }
  }

  return { isValid: true, errorMessage: '' };
}
