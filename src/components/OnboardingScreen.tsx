import React, { useState } from 'react';
import { PyThrowLogo } from './PyThrowLogo';

interface OnboardingScreenProps {
  onAccept: () => void;
  onViewTerms: () => void;
  onViewPrivacy: () => void;
}

export const OnboardingScreen: React.FC<OnboardingScreenProps> = ({
  onAccept,
  onViewTerms,
  onViewPrivacy,
}) => {
  const [termsChecked, setTermsChecked] = useState(false);
  const [privacyChecked, setPrivacyChecked] = useState(false);
  const [exited, setExited] = useState(false);

  const canContinue = termsChecked && privacyChecked;

  if (exited) {
    return (
      <div className="h-full w-full bg-[#101418] flex items-center justify-center p-6">
        <div className="w-full max-w-md bg-[#171B21] border border-[#334050] rounded-2xl p-7 text-center space-y-4">
          <div className="w-16 h-16 rounded-2xl overflow-hidden mx-auto">
            <PyThrowLogo className="w-full h-full" />
          </div>
          <h1 className="text-xl font-bold text-[#F3F5F7]">Py Throw Closed</h1>
          <p className="text-sm text-[#B7C0CA]">
            You must review and accept the Terms &amp; Conditions and Privacy Policy to continue using Py Throw.
          </p>
          <button
            type="button"
            onClick={() => setExited(false)}
            className="w-full h-12 rounded-xl bg-[#4D9DFF] hover:bg-[#2E7FE3] text-sm font-semibold text-[#F3F5F7] transition-colors cursor-pointer"
          >
            Review Policies
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="h-full w-full bg-[#101418] flex items-center justify-center p-4 sm:p-6 overflow-y-auto">
      <div className="w-full max-w-md bg-[#171B21] border border-[#334050] rounded-[20px] p-7 shadow-2xl my-auto">
        <div className="flex flex-col items-center text-center mb-6">
          <div className="w-[70px] h-[70px] rounded-[15px] overflow-hidden mb-4">
            <PyThrowLogo className="w-full h-full" />
          </div>
          <h1 className="text-2xl font-bold text-[#F3F5F7] mb-1.5">Welcome to Py Throw</h1>
          <p className="text-xs text-[#B7C0CA] mb-4">Your Python Learning Companion</p>
          <div className="w-10 h-1 rounded-full bg-[#4D9DFF]" />
        </div>

        <div className="bg-[#252D38] border border-[#334050] rounded-xl p-4 mb-5">
          <p className="text-xs text-[#B7C0CA] leading-relaxed">
            To use this app, please review and accept our policies. Your data stays on your device — completely private and secure.
          </p>
        </div>

        <div className="space-y-3 mb-6">
          {/* Terms & Conditions */}
          <div className="flex items-center gap-3 bg-[#1E242C] border border-[#334050] rounded-xl p-4">
            <input
              id="cb-terms"
              type="checkbox"
              checked={termsChecked}
              onChange={(e) => setTermsChecked(e.target.checked)}
              className="w-4 h-4 accent-[#4D9DFF] cursor-pointer shrink-0"
            />
            <label htmlFor="cb-terms" className="flex-1 min-w-0 cursor-pointer">
              <div className="text-sm font-bold text-[#F3F5F7]">Terms &amp; Conditions</div>
              <div className="text-xs text-[#B7C0CA]">Learn about usage policies</div>
            </label>
            <button
              type="button"
              onClick={onViewTerms}
              className="px-2 py-1 text-xs font-bold text-[#4D9DFF] underline hover:text-[#66C8FF] shrink-0 cursor-pointer"
            >
              View
            </button>
          </div>

          {/* Privacy Policy */}
          <div className="flex items-center gap-3 bg-[#1E242C] border border-[#334050] rounded-xl p-4">
            <input
              id="cb-privacy"
              type="checkbox"
              checked={privacyChecked}
              onChange={(e) => setPrivacyChecked(e.target.checked)}
              className="w-4 h-4 accent-[#4D9DFF] cursor-pointer shrink-0"
            />
            <label htmlFor="cb-privacy" className="flex-1 min-w-0 cursor-pointer">
              <div className="text-sm font-bold text-[#F3F5F7]">Privacy Policy</div>
              <div className="text-xs text-[#B7C0CA]">How we protect your data</div>
            </label>
            <button
              type="button"
              onClick={onViewPrivacy}
              className="px-2 py-1 text-xs font-bold text-[#4D9DFF] underline hover:text-[#66C8FF] shrink-0 cursor-pointer"
            >
              View
            </button>
          </div>
        </div>

        <div className="space-y-3">
          <button
            type="button"
            disabled={!canContinue}
            onClick={onAccept}
            className={`w-full h-12 rounded-xl text-sm font-semibold transition-colors ${
              canContinue
                ? 'bg-[#4D9DFF] hover:bg-[#2E7FE3] text-[#F3F5F7] cursor-pointer'
                : 'bg-[#252D38] text-[#8C98A7] cursor-not-allowed opacity-60'
            }`}
          >
            Accept &amp; Continue
          </button>
          <button
            type="button"
            onClick={() => setExited(true)}
            className="w-full h-12 rounded-xl border border-[#334050] bg-transparent hover:bg-[#1E242C] text-sm font-medium text-[#F3F5F7] transition-colors cursor-pointer"
          >
            Exit App
          </button>
        </div>
      </div>
    </div>
  );
};
