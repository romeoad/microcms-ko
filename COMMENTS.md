# Author's comments

Core backend functionality was done manually using file storage with synchronized access to avoid race conditions. Since it is
a simple application there was no need to introduce interfaces for store and service. Model classes are realised using
Record type and they are reused in API calls.

Then frontend application was created using OpenCode with OpenAI GPT models: Sol for planning and analysing changes and
Luna for executing these plans. Some frontend changes were done manually, most of the code was generated.

Next modifications were done with OpenCode along with manual changes where appropriate. Switching from String to LocalDate
was done manually, initial post processing (sorting and addind IDs) was done with agentic coding.

OpenCode was used to address time limitations and to demonstrate how it can be used to speed up development. It was used for generating code, 
refactoring, and planning changes with human supervising it's output. It was also used to generate tests and to create a frontend application
as nextjs is not very familiar to me.

Post versioning was planned and implemented with OpenCode entirely. It was used to plan the changes, generate code and tests, 
and to refactor the code. Further improvements to the post storage is possible, the most notable would be placing posts
in a database storage instead of a flat file. This would allow for more efficient storage and retrieval of posts, as well as better scalability and performance.

Image upload to directory/file storage was implemented with OpenCode.