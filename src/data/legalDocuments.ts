export interface LegalSection {
  heading: string;
  body: string;
}

export const PRIVACY_POLICY_SECTIONS: LegalSection[] = [
  {
    heading: '1. Introduction & Educational Purpose',
    body: "Py Throw is an educational, fully offline-capable Python code editor and execution application developed by Rup's Laboratory. It is built to help users learn, practice, and explore computer programming in a safe, local environment. We believe privacy is a fundamental right, which is why Py Throw is engineered to operate locally without collecting or transmitting personal user data.",
  },
  {
    heading: '2. Zero Personal Data Collection',
    body: 'We do not collect, store, transmit, or share any personal information. Specifically:\n• No User Accounts: You do not need to register, create an account, or log in.\n• No Personal Identifiers: We never request your name, email, phone number, contacts, or location.\n• No Code Telemetry: Your scripts and source code stay strictly in your workspace.',
  },
  {
    heading: '3. Local Storage & File Access',
    body: 'Py Throw manages your saved Python (.py) and text (.txt) files locally in your browser storage, and supports explicit file import/export through your system file picker. We do not access, scan, or index any files outside what you explicitly open or create.',
  },
  {
    heading: '4. Privacy-First Architecture',
    body: 'Your settings, saved scripts, and feedback entries remain strictly in local browser storage. Code execution occurs cleanly in an isolated Python 3 runtime session without tracking or third-party cloud uploads.',
  },
  {
    heading: '5. Third-Party Open Source Libraries',
    body: 'Py Throw utilizes trusted open-source libraries to power its editor, terminal, and runtime:\n\n• Python 3 Runtime: Local Python code interpretation.\n• CodeMirror 6: Syntax highlighting, text editing, auto-completion, and line numbering engine.\n• React & Tailwind CSS: Responsive user interface components.\n\nNone of these libraries include analytics, tracking SDKs, or background telemetries.',
  },
  {
    heading: '6. No Analytics, Tracking, or Advertising',
    body: '• No Ads: Py Throw contains zero advertisements or ad-network SDKs.\n• No Analytics: We do not track user events, navigation flows, or session durations externally.\n• No Crash Telemetry: Crash logs are not transmitted across third-party networks.',
  },
  {
    heading: '7. Security & Runtime Safeguards',
    body: 'To provide a stable learning environment, Py Throw includes built-in safeguards against runaway computations (such as excessive exponentiation or extreme memory allocations) and provides execution cancellation controls to allow users to pause or halt running scripts at any time.',
  },
  {
    heading: "8. Children's Privacy",
    body: 'Py Throw is designed for students and learners aged 13 and older. Because we do not collect any personal data, no identifiable information from minors is ever gathered, stored, or processed.',
  },
  {
    heading: '9. Changes to This Privacy Policy',
    body: 'We may update this Privacy Policy from time to time. Any revisions will be reflected inside the application with an updated "Last Updated" date. Continued use of Py Throw represents your agreement to the updated policy.',
  },
  {
    heading: '10. Contact Us',
    body: 'Email: pythrowsprt@gmail.com\n\nIf you have any questions or feedback regarding this Privacy Policy, please contact us at the email above.',
  },
];

export const TERMS_CONDITIONS_SECTIONS: LegalSection[] = [
  {
    heading: '1. Agreement to Terms',
    body: "Py Throw is an educational programming and Python learning application developed by Rup's Laboratory. By accessing or using Py Throw, you agree to be bound by these Terms & Conditions. If you do not agree to these terms, please do not use the application.",
  },
  {
    heading: '2. Educational & Learning Purpose',
    body: 'Py Throw is designed and provided solely for educational, learning, and study purposes. It provides a local development environment to help users learn programming concepts, understand Python syntax, and practice writing and executing code.\n\nThe application is never intended, designed, or authorized to cause harm, disruption, damage, or unauthorized access to any person, device, operating system, network, service, or data.',
  },
  {
    heading: '3. Age Requirement & Eligibility',
    body: 'This application is intended for users who are at least 13 years of age. If you are between the ages of 13 and 18, you represent that you have reviewed these terms with your parent or legal guardian and obtained their permission to use the application.',
  },
  {
    heading: '4. Responsible & Lawful Use',
    body: 'You agree to use Py Throw exclusively in a responsible, ethical, and lawful manner. You expressly agree NOT to use the application for:\n• Developing, compiling, testing, or executing malware, viruses, worms, trojans, spyware, or malicious payloads.\n• Attempting unauthorized access, penetration testing without written consent, network probing, or system exploitation.\n• Disrupting, overwhelming, or interfering with any device, network, server, or digital service.\n• Violating any applicable local, state, national, or international laws or regulations.\n• Infringing upon the privacy, intellectual property, or legal rights of any person or organization.',
  },
  {
    heading: '5. User Responsibility for Code Execution',
    body: 'All code, scripts, files, and logic that you write, import, or execute within Py Throw are your sole responsibility. The developer does not inspect, monitor, or control user-authored code. You acknowledge and accept full responsibility for all effects, outcomes, and computational consequences resulting from the execution of your code.',
  },
  {
    heading: '6. Intellectual Property',
    body: "User Ownership: You retain full ownership, copyright, and intellectual property rights in and to the original code and scripts you create.\n\nApp Ownership: The Py Throw application, including its source code, UI designs, graphics, branding, and bundled example scripts, is the intellectual property of Rup's Laboratory. You may not decompile, reverse engineer, extract source code, or redistribute the application without express written authorization.",
  },
  {
    heading: '7. Local Storage & File Safety',
    body: 'All files are saved and managed locally in your browser workspace storage. Py Throw does not provide cloud synchronization or automated remote backups. You are solely responsible for maintaining backups of your important files and code.',
  },
  {
    heading: '8. Third-Party Open Source Libraries',
    body: 'Py Throw incorporates trusted open-source software libraries, including Python 3, CodeMirror, React, and Express. These libraries are provided under their respective open-source licenses.',
  },
  {
    heading: '9. Disclaimer of Warranties',
    body: 'Py Throw is provided on an "AS IS" and "AS AVAILABLE" basis without warranties of any kind, either express or implied, including but not limited to implied warranties of merchantability, fitness for a particular purpose, non-infringement, or uninterrupted, error-free operation. Your use of the application is at your sole risk.',
  },
  {
    heading: '10. Limitation of Liability & Indemnity',
    body: "To the maximum extent permitted by applicable law, Rup's Laboratory and its contributors shall not be liable for any direct, indirect, incidental, special, consequential, or punitive damages, including loss of data, device malfunction, or business interruption arising out of your use of or inability to use the application.\n\nYou agree to indemnify, defend, and hold harmless Rup's Laboratory from and against any claims, liabilities, damages, or costs resulting from your violation of these terms or any unlawful code execution.",
  },
  {
    heading: '11. Changes to Terms',
    body: 'We reserve the right to revise or update these Terms & Conditions at any time. When updates are published, the "Last Updated" date at the top of this document will be modified. Continued use of the application following any changes signifies your acceptance of the updated terms.',
  },
  {
    heading: '12. Governing Law & Jurisdiction',
    body: 'These terms shall be governed by and construed in accordance with the laws of India, without regard to its conflict of law principles. Any dispute arising out of or relating to these terms shall be subject to the exclusive jurisdiction of the courts located in India.',
  },
  {
    heading: '13. Contact Us',
    body: 'Email: pythrowsprt@gmail.com\n\nIf you have any questions or feedback regarding these Terms & Conditions, please reach out to us at the email above.',
  },
];
