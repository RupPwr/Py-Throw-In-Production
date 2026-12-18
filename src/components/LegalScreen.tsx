import React from 'react';
import { ArrowLeft, ExternalLink } from 'lucide-react';
import { PRIVACY_POLICY_SECTIONS, TERMS_CONDITIONS_SECTIONS } from '../data/legalDocuments';

interface LegalScreenProps {
  mode: 'privacy' | 'terms';
  onBack: () => void;
  onViewTerms?: () => void;
}

export const LegalScreen: React.FC<LegalScreenProps> = ({
  mode,
  onBack,
  onViewTerms,
}) => {
  const isPrivacy = mode === 'privacy';
  const title = isPrivacy ? 'Privacy Policy' : 'Terms & Conditions';
  const sections = isPrivacy ? PRIVACY_POLICY_SECTIONS : TERMS_CONDITIONS_SECTIONS;
  const externalUrl = isPrivacy
    ? 'http://pythrowppandtc.blogspot.com/2026/01/pythrowprivacypolicy.html'
    : 'http://pythrowppandtc.blogspot.com/2026/01/pythrowtremsconditions.html';

  return (
    <div className="flex flex-col h-full bg-[#101418] text-[#F3F5F7]">
      <header className="h-14 px-2 flex items-center justify-between bg-[#101418] border-b border-[#27313D] shrink-0">
        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onBack}
            className="w-11 h-11 flex items-center justify-center rounded-lg text-[#F3F5F7] hover:bg-[#1E242C] transition-colors cursor-pointer"
            aria-label="Back"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <h1 className="text-lg font-bold text-[#F3F5F7]">{title}</h1>
        </div>

        <a
          href={externalUrl}
          target="_blank"
          rel="noopener noreferrer"
          className="w-11 h-11 flex items-center justify-center rounded-lg text-[#F3F5F7] hover:bg-[#1E242C] transition-colors"
          aria-label="Open external policy link"
          title="Open in Browser"
        >
          <ExternalLink className="w-4 h-4" />
        </a>
      </header>

      <div className="flex-1 min-h-0 overflow-y-auto">
        <div className="max-w-3xl mx-auto px-4 sm:px-6 py-6 pb-16">
          <h2 className="text-2xl font-bold text-[#F3F5F7] mb-1">{title}</h2>
          <p className="text-sm text-[#B7C0CA] mb-4">Py Throw App</p>
          <p className="text-xs text-[#8C98A7] mb-1">Last Updated: August 2026</p>
          <p className="text-xs text-[#8C98A7] mb-6">Developed by: Rup&apos;s Laboratory</p>

          <div className="space-y-5">
            {sections.map((section) => (
              <section key={section.heading}>
                <h3 className="text-base font-bold text-[#F3F5F7] mb-2">{section.heading}</h3>
                <p className="text-sm text-[#B7C0CA] whitespace-pre-line leading-relaxed">
                  {section.body}
                </p>
              </section>
            ))}
          </div>

          <div className="border-t border-[#252D38] my-6" />

          <p className="text-xs text-[#8C98A7] text-center mb-5">
            (c) 2026 Py Throw. All rights reserved. | Rup&apos;s Laboratory
          </p>

          {isPrivacy && onViewTerms && (
            <button
              type="button"
              onClick={onViewTerms}
              className="w-full h-12 rounded-xl bg-[#4D9DFF] hover:bg-[#2E7FE3] text-sm font-semibold text-[#F3F5F7] transition-colors cursor-pointer"
            >
              View Terms &amp; Conditions
            </button>
          )}
        </div>
      </div>
    </div>
  );
};
