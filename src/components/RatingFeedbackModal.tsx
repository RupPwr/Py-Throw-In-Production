import React, { useState } from 'react';
import { ExternalLink, Star } from 'lucide-react';
import { PyThrowLogo } from './PyThrowLogo';
import { saveFeedbackLocally } from '../utils/ratingFeedback';

interface RatingFeedbackModalProps {
  onClose: () => void;
  onToast: (message: string) => void;
}

const SCORE_LABELS: Record<number, string> = {
  1: '1 Star - Needs Improvement',
  2: '2 Stars - Fair',
  3: '3 Stars - Good',
  4: '4 Stars - Very Good',
  5: '5 Stars - Excellent!',
};

export const RatingFeedbackModal: React.FC<RatingFeedbackModalProps> = ({
  onClose,
  onToast,
}) => {
  const [rating, setRating] = useState(5);
  const [comment, setComment] = useState('');

  const handleSubmit = () => {
    saveFeedbackLocally(rating, comment.trim());
    onClose();
    onToast('Thank you for your feedback!');
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/75 flex items-center justify-center p-4">
      <div className="w-full max-w-sm bg-[#1E242C] border border-[#334050] rounded-[20px] p-6">
        <div className="flex flex-col items-center text-center mb-4">
          <div className="w-14 h-14 rounded-[14px] overflow-hidden mb-3 bg-[#171B21]">
            <PyThrowLogo className="w-full h-full" />
          </div>
          <h2 className="text-xl font-bold text-white">Enjoying Pythrow?</h2>
          <p className="text-xs text-[#B7C0CA] mt-1.5 leading-relaxed">
            Your feedback helps us make Python coding even better.
          </p>
        </div>

        {/* 5-Star Selector */}
        <div className="flex items-center justify-center gap-2 my-2">
          {[1, 2, 3, 4, 5].map((starNum) => {
            const filled = starNum <= rating;
            return (
              <button
                key={starNum}
                type="button"
                onClick={() => setRating(starNum)}
                className="w-11 h-11 flex items-center justify-center rounded-lg hover:bg-[#252D38] transition-colors cursor-pointer"
                aria-label={`${starNum} Star${starNum > 1 ? 's' : ''}`}
              >
                <Star
                  className={`w-7 h-7 ${
                    filled ? 'text-[#FFA657] fill-[#FFA657]' : 'text-[#8C98A7]'
                  }`}
                />
              </button>
            );
          })}
        </div>

        <p className="text-center text-xs font-bold text-[#4D9DFF] mb-4">
          {SCORE_LABELS[rating] || 'Tap a star to rate'}
        </p>

        <textarea
          value={comment}
          onChange={(e) => setComment(e.target.value)}
          placeholder="Tell us what you love or what we can improve..."
          rows={3}
          className="w-full bg-[#171B21] border border-[#27313D] rounded-xl p-3.5 text-xs text-[#F3F5F7] placeholder-[#8C98A7] focus:outline-none focus:border-[#4D9DFF] resize-none mb-5"
        />

        <div className="space-y-2.5">
          <a
            href="https://play.google.com/store/apps/details?id=com.pythrow.arm"
            target="_blank"
            rel="noopener noreferrer"
            onClick={() => {
              saveFeedbackLocally(rating, comment.trim());
              onClose();
            }}
            className="w-full h-12 rounded-xl bg-[#4D9DFF] hover:bg-[#2E7FE3] text-sm font-bold text-white flex items-center justify-center gap-2 transition-colors"
          >
            <span>Rate on Google Play</span>
            <ExternalLink className="w-4 h-4" />
          </a>

          <button
            type="button"
            onClick={handleSubmit}
            className="w-full h-12 rounded-xl bg-[#252D38] border border-[#334050] hover:bg-[#2f3947] text-sm font-bold text-[#F3F5F7] transition-colors cursor-pointer"
          >
            Submit Feedback
          </button>

          <button
            type="button"
            onClick={onClose}
            className="w-full py-2 text-xs font-bold text-[#8C98A7] hover:text-[#F3F5F7] transition-colors cursor-pointer"
          >
            Maybe Later
          </button>
        </div>
      </div>
    </div>
  );
};
