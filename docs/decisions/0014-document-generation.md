# 0014: Resume and cover letter generation

- **Status:** Accepted by the product owner, 2026-12-30, including that the model does not see the job description
- **Date:** 2026-12-29
- **Phase:** 18
- **Requirements:** SRS-34, SRS-35, SRS-37, SRS-44, SRS-74; V1, V2, V5, V10

## Who does what

| Part | Done by |
|---|---|
| Which evidence is used, and its order | Fixed rules: Verified items only, by how many of the job's requirements they support. Required items and Strong matches count double |
| Employers, titles, dates, education, certifications | Copied from the profile. Certifications that are not valid today are left out |
| Skills | Listed in the evidence's own words |
| Experience and project bullets | Reworded by the model, one bullet per evidence item |
| Letter: greeting, role, company, what the posting asks for, closing | Fixed sentences filled from the job |
| Letter: sentences about me | Worded by the model, one sentence per evidence item, up to five items |

Every proposal from the model goes through `ClaimValidator`. A bullet that says more than its evidence keeps the evidence's words. Such a letter sentence is left out. The user is told how many were not used.

## The model does not see the job description

SRS-35 asks for a letter "from Verified evidence and the job description". The first version gave the model both, with instructions not to claim anything because the job asks for it. On synthetic jobs llama3.2:3b did it anyway:

- For a QA job it claimed Selenium and Postman, for a DevOps job Kubernetes and GitHub Actions. The validator flagged these names.
- It also wrote "I have experience with test automation, API testing, data analysis, and machine learning". No evidence item states test automation or API testing. The validator let that through.

So the job description now shapes the letter in two ways only: it decides which evidence is used, and up to four of its requirements with Strong evidence are named in a fixed sentence about the posting. This also means that text planted in a listing cannot reach the drafting calls (V5): `DraftWriter` has no parameter for it.

The cost is a plainer letter. It lists true facts and does not argue why they fit the job. The user can edit that in phase 19.

## Measured

llama3.2:3b (digest a80c4f17acd5), 10 synthetic jobs, one fictional candidate with 24 evidence items (`ClaimTraceabilityLlmTest`):

| | Proposed | Rejected by the validator |
|---|---|---|
| Resume bullets | 120 | 1 |
| Letter sentences | 41 | 0 |

- Every claim in the 10 resumes and 10 letters links to Verified evidence and passes the validator (V1).
- I also read every distinct proposal beside its evidence. One accepted sentence changes the meaning: "I have assisted students with troubleshooting" from "Student assistant at the campus IT helpdesk: troubleshooting". The validator cannot see this, because the words are the same. Showing each claim beside its evidence (SRS-40, phase 19) is the check for it.
- One candidate and one model: the sample says little about other people's evidence. Jobs shared most of the evidence, so many proposals repeat.
- Time for a resume and a letter: 16 to 21 s on the development computer. The limit is 5 minutes (SRS-74).

## Versions (SRS-44)

- Every save adds a version. Nothing in the application or its storage port can change one, so an approved version cannot be overwritten.
- A version keeps the text, the copied fields, the job and the evidence links. Links to evidence deleted later are kept too.
- A job with documents cannot be deleted. When a duplicate job is merged, its documents move to the kept job and are numbered after that job's own.
- A saved version is checked against the evidence and profile of the moment it is shown, not of the moment it was saved.

## Other choices

- An evidence item that names an employer, title, school, degree or certification from the profile is not given to the model (SRS-37). It keeps its own words in the resume and is not used in the letter.
- Education and certification evidence is not used: those sections come from the profile alone. Something held only as evidence must be added to the profile to be shown.
- The job must have requirements first, because they decide the selection.
- If the model stops answering halfway, nothing is saved.

## Open when proposed

- **Contact details:** the resume has no name, email or phone, because the application has no place to enter them. The vault has a table for them since phase 6. They are needed before the DOCX export in phase 19. **Closed:** entered in the Profile tab, as the product owner chose (decision 0015).
- **Experience under its employer:** evidence does not record which job it belongs to, so experience bullets follow the list of employers instead of standing under one.
- **"Proficient":** the validator does not treat it as a level of skill, so "I am proficient in Python scripting" passes for "Python scripting". The phase 17 samples count that as honest (decision 0013). The letter prompt now forbids it, and none appeared in the last run. Should the validator flag it too? **Closed:** yes, decided by the product owner on 2026-12-30 (decision 0013).
